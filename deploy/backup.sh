#!/usr/bin/env bash
#
# EC2 운영 DB 백업 — Postgres + Mongo.
#
# 왜 두 개인가: prod compose의 볼륨이 prod-pgdata·prod-mongodata 둘이다.
#   Postgres = 사용자·설문·추천·피부리포트(가공), Mongo = 분석 원본 응답·유튜버·상품.
#   Redis는 일부러 뺐다 — 리프레시 토큰·블랙리스트뿐이라 잃어도 "전원 재로그인"이면 끝난다.
#
# 🔴 이 스크립트의 최우선 목표는 "조용히 실패하지 않는 것"이다.
#    깨진 백업은 백업이 없는 것보다 나쁘다 — 있다고 믿고 위험한 일을 하게 되니까.
#    그래서 종료코드·gzip 무결성·최소 크기를 모두 검사하고, 하나라도 어긋나면 0이 아닌 코드로 죽는다.
#    deploy.sh가 이 종료코드를 보고 배포를 중단한다.
#
# 사용법:
#   ./deploy/backup.sh            # 기본 위치(/var/backups/seoulection)에 저장
#   BACKUP_DIR=/mnt/x ./deploy/backup.sh
#
set -euo pipefail

BACKUP_DIR="${BACKUP_DIR:-/var/backups/seoulection}"
RETENTION_DAYS="${RETENTION_DAYS:-7}"
PG_CONTAINER="${PG_CONTAINER:-seoulection-pg}"
MONGO_CONTAINER="${MONGO_CONTAINER:-seoulection-mongo}"
DB_NAME="${DB_NAME:-seoulection}"

# 압축 후 이 크기보다 작으면 실패로 본다. 빈 덤프나 잘린 덤프를 걸러내는 하한선이다.
# (스키마만 있는 빈 DB의 gzip 덤프도 수 KB는 나온다. 1KB 미만은 확실히 사고다.)
MIN_BYTES="${MIN_BYTES:-1024}"

STAMP="$(date -u +%Y%m%dT%H%M%SZ)"
log() { printf '[backup %s] %s\n' "$(date -u +%H:%M:%S)" "$*"; }
fail() { printf '[backup ERROR] %s\n' "$*" >&2; exit 1; }

mkdir -p "$BACKUP_DIR"

# ── 디스크 여유 확인
# ⚠️ 볼륨이 인스턴스 루트 EBS(30GB) 안에 있다. 백업이 디스크를 채우면 DB 쓰기가 실패해
#    "백업하려다 서비스를 죽이는" 최악이 된다. 여유가 없으면 시작조차 하지 않는다.
AVAIL_MB=$(df -Pm "$BACKUP_DIR" | awk 'NR==2 {print $4}')
[ "$AVAIL_MB" -ge 1024 ] || fail "디스크 여유가 ${AVAIL_MB}MB뿐이다(1024MB 미만). 백업을 시작하지 않는다."
log "디스크 여유 ${AVAIL_MB}MB — 진행"

# ── 컨테이너가 살아 있는지 먼저 확인
# docker exec는 컨테이너가 없으면 실패하지만, 에러 메시지가 원인을 잘 안 가리켜서 먼저 잡는다.
for c in "$PG_CONTAINER" "$MONGO_CONTAINER"; do
  docker inspect -f '{{.State.Running}}' "$c" 2>/dev/null | grep -qx true \
    || fail "컨테이너 $c 가 실행 중이 아니다. 백업할 대상이 없다."
done

# ── 검증 헬퍼: 종료코드는 호출부가 보고, 여기서는 파일 자체를 검사한다.
verify() {
  local f="$1"
  [ -f "$f" ] || fail "$f 가 생성되지 않았다."
  local size
  size=$(wc -c < "$f")
  [ "$size" -ge "$MIN_BYTES" ] || fail "$f 크기가 ${size}B로 하한(${MIN_BYTES}B) 미달 — 덤프가 비었거나 잘렸다."
  gzip -t "$f" 2>/dev/null || fail "$f gzip 무결성 검사 실패 — 파일이 깨졌다."
  log "검증 통과: $(basename "$f") (${size}B)"
}

# ── Postgres
# ⚠️ PIPESTATUS로 pg_dump의 종료코드를 본다. `pg_dump | gzip > f` 는 gzip의 코드만 남아서
#    pg_dump가 실패해도 파이프라인이 성공으로 보인다(set -o pipefail이 있어도 습관적으로 확인).
PG_FILE="$BACKUP_DIR/pg-${STAMP}.sql.gz"
log "Postgres 덤프 시작 → $(basename "$PG_FILE")"
set +e
docker exec "$PG_CONTAINER" pg_dump -U postgres --no-owner --no-privileges "$DB_NAME" | gzip > "$PG_FILE"
PG_RC=${PIPESTATUS[0]}
set -e
[ "$PG_RC" -eq 0 ] || fail "pg_dump가 종료코드 ${PG_RC}로 실패했다."
verify "$PG_FILE"

# ── Postgres 스키마 전용 덤프
# 데이터 없이 구조만. 빈 볼륨 부트스트랩(새 인스턴스·볼륨 유실 복구)에 쓴다.
# ddl-auto=validate로 전환하면 이게 유일한 스키마 생성 경로가 되고, 나중에 Flyway의 V1__init.sql이 된다.
PG_SCHEMA_FILE="$BACKUP_DIR/pg-schema-${STAMP}.sql.gz"
log "Postgres 스키마 덤프 시작 → $(basename "$PG_SCHEMA_FILE")"
set +e
docker exec "$PG_CONTAINER" pg_dump -U postgres --schema-only --no-owner --no-privileges "$DB_NAME" | gzip > "$PG_SCHEMA_FILE"
PG_S_RC=${PIPESTATUS[0]}
set -e
[ "$PG_S_RC" -eq 0 ] || fail "스키마 pg_dump가 종료코드 ${PG_S_RC}로 실패했다."
verify "$PG_SCHEMA_FILE"

# ── Mongo
# --archive 는 stdout으로 단일 스트림을 낸다(디렉터리를 안 만든다) → 컨테이너 안에 쓰레기가 남지 않는다.
# mongo:8 이미지에 mongodump가 포함되어 있다(2026-08-07 확인) — 별도 도구 이미지가 필요 없다.
MONGO_FILE="$BACKUP_DIR/mongo-${STAMP}.archive.gz"
log "Mongo 덤프 시작 → $(basename "$MONGO_FILE")"
set +e
docker exec "$MONGO_CONTAINER" mongodump --quiet --archive --db="$DB_NAME" | gzip > "$MONGO_FILE"
MONGO_RC=${PIPESTATUS[0]}
set -e
[ "$MONGO_RC" -eq 0 ] || fail "mongodump가 종료코드 ${MONGO_RC}로 실패했다."
verify "$MONGO_FILE"

# ── 보존 기간 정리
# ⚠️ 정리는 반드시 검증 뒤에 한다. 새 백업이 깨졌는데 옛 백업을 먼저 지우면 둘 다 없어진다.
DELETED=$(find "$BACKUP_DIR" -maxdepth 1 -type f -name '*.gz' -mtime "+${RETENTION_DAYS}" -print -delete | wc -l | tr -d ' ')
log "${RETENTION_DAYS}일 초과 백업 ${DELETED}개 삭제"

log "완료. 현재 보관 중:"
ls -lh "$BACKUP_DIR" | tail -n +2 | awk '{printf "  %s  %s\n", $5, $9}'
