#!/bin/bash
# 상품 카탈로그 53개 → 102개 교체를 운영 EC2에서 실행한다.
#
# 순서가 중요하다:
#   1) 백업        — 되돌릴 방법 없이 시작하지 않는다
#   2) Postgres    — 단일 트랜잭션. 가드에 걸리면 아무것도 안 바뀐다
#   3) Redis       — 커밋 뒤에만. 트랜잭션 밖이라 순서로 피해를 줄인다
#
# 2)가 실패하면 3)은 돌지 않는다. 반대로 3)만 실패하면 재실행하면 된다.
#
# 사용:
#   sudo ./migrate_catalog_102.sh /path/to/postgres-init      # 실행
#   DRY_RUN=1 sudo ./migrate_catalog_102.sh /path/to/postgres-init
set -euo pipefail

CSV_DIR="${1:?CSV 디렉터리를 넘겨라 (seoulection-server/postgres-init)}"
PG_CONTAINER="${PG_CONTAINER:-seoulection-pg}"
REDIS_CONTAINER="${REDIS_CONTAINER:-seoulection-redis}"
DB_USER="${POSTGRES_USER:-postgres}"
DB_NAME="${POSTGRES_DB:-seoulection}"
DRY_RUN="${DRY_RUN:-0}"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
STAMP="$(date +%Y%m%d-%H%M%S)"
WORK="/tmp/catalog102-$STAMP"

CSVS=(
  product_catalog.csv products_url.csv products_normalized.csv
  product_inci_analysis.csv product_reviews.csv youtuber_reviews.csv
)

log() { echo "[$(date +%H:%M:%S)] $*"; }

# ── 0. 사전 점검 ─────────────────────────────────────────────────────────────
for c in "$PG_CONTAINER" "$REDIS_CONTAINER"; do
  docker inspect -f '{{.State.Running}}' "$c" 2>/dev/null | grep -qx true \
    || { echo "컨테이너가 떠 있지 않다: $c" >&2; exit 1; }
done
for f in "${CSVS[@]}"; do
  [[ -s "$CSV_DIR/$f" ]] || { echo "CSV가 없거나 비었다: $CSV_DIR/$f" >&2; exit 1; }
done
log "CSV ${#CSVS[@]}개 확인, 컨테이너 확인"

# ── 1. 백업 ──────────────────────────────────────────────────────────────────
mkdir -p "$WORK"
BACKUP="$WORK/pg-before-migration.sql.gz"
log "백업 → $BACKUP"
docker exec "$PG_CONTAINER" pg_dump -U "$DB_USER" --no-owner --no-privileges "$DB_NAME" \
  | gzip > "$BACKUP"
gzip -t "$BACKUP" || { echo "백업이 깨졌다. 중단한다." >&2; exit 1; }
log "백업 완료 ($(du -h "$BACKUP" | cut -f1))"

# Redis 제외 목록도 원본을 남긴다 — 되돌릴 때 필요하다.
REDIS_BEFORE="$WORK/redis-exclusions-before.txt"
docker exec "$REDIS_CONTAINER" redis-cli --scan --pattern 'recommendation:excluded-products:*' \
  | while read -r k; do
      echo "== $k ttl=$(docker exec "$REDIS_CONTAINER" redis-cli TTL "$k")"
      docker exec "$REDIS_CONTAINER" redis-cli ZRANGE "$k" 0 -1 WITHSCORES
    done > "$REDIS_BEFORE"
log "Redis 원본 → $REDIS_BEFORE"

if [[ "$DRY_RUN" == "1" ]]; then
  log "DRY_RUN=1 — 백업만 하고 종료한다"
  exit 0
fi

# ── 2. Postgres (단일 트랜잭션) ──────────────────────────────────────────────
docker exec "$PG_CONTAINER" mkdir -p /tmp/catalog102
for f in "${CSVS[@]}"; do
  docker cp "$CSV_DIR/$f" "$PG_CONTAINER:/tmp/catalog102/$f"
done
log "CSV를 컨테이너로 복사"

log "마이그레이션 실행 (단일 트랜잭션)"
docker exec -i "$PG_CONTAINER" psql -U "$DB_USER" -d "$DB_NAME" -v ON_ERROR_STOP=1 \
  < "$SCRIPT_DIR/migrate_catalog_102.sql"
log "Postgres 커밋 완료"

# 변환표를 꺼내 Redis 단계로 넘긴다.
ID_MAP="$WORK/catalog_id_map.csv"
docker exec "$PG_CONTAINER" psql -U "$DB_USER" -d "$DB_NAME" -At -F, -c \
  "copy (select old_id, new_id from catalog_id_migration order by old_id::int) to stdout with (format csv, header true)" \
  > "$ID_MAP"
log "변환표 $(( $(wc -l < "$ID_MAP") - 1 ))건 → $ID_MAP"

# ── 3. Redis ─────────────────────────────────────────────────────────────────
# 커밋된 뒤에만 돈다. 실패해도 Postgres는 이미 정상이라 이 단계만 다시 돌리면 된다.
#
# 접속 주소를 정하는 순서: REDIS_URL 로 직접 주면 그걸 쓰고, 없으면 컨테이너
# 내부 IP를 쓴다. 호스트가 도커 네트워크에 닿는 Linux에서는 후자로 충분하지만
# macOS/Windows나 커스텀 네트워크에서는 닿지 않는다. 그래서 실제로 붙는지 먼저
# 확인하고, 안 되면 게시된 포트로 물러선 뒤 그래도 안 되면 멈춘다 — 깨진 URL로
# "키 0개"라고 조용히 끝나면 변환이 안 된 걸 모르고 넘어가게 된다.
resolve_redis_url() {
  if [[ -n "${REDIS_URL:-}" ]]; then
    echo "$REDIS_URL"; return
  fi
  local ip port
  ip="$(docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' "$REDIS_CONTAINER" 2>/dev/null || true)"
  if [[ -n "$ip" ]] && (exec 3<>"/dev/tcp/$ip/6379") 2>/dev/null; then
    echo "redis://$ip:6379/0"; return
  fi
  port="$(docker port "$REDIS_CONTAINER" 6379/tcp 2>/dev/null | head -1 | sed 's/.*://')"
  if [[ -n "$port" ]] && (exec 3<>"/dev/tcp/127.0.0.1/$port") 2>/dev/null; then
    echo "redis://127.0.0.1:$port/0"; return
  fi
  echo "Redis에 붙을 주소를 찾지 못했다. REDIS_URL=redis://호스트:포트/0 으로 직접 지정하고" >&2
  echo "이 스크립트 대신 remap_redis_exclusions.py 를 --id-map $ID_MAP 으로 실행하라." >&2
  exit 1
}
REDIS_TARGET="$(resolve_redis_url)"
log "Redis 접속 대상: $REDIS_TARGET"

# 먼저 무엇이 바뀌는지 전부 보여준다 — 키가 여러 개라 형식이 다른 게 섞여 있으면
# 여기서 드러난다.
log "Redis 변환 미리보기"
python3 "$SCRIPT_DIR/remap_redis_exclusions.py" --id-map "$ID_MAP" --url "$REDIS_TARGET" --dry-run

log "Redis 제외 목록 변환"
python3 "$SCRIPT_DIR/remap_redis_exclusions.py" --id-map "$ID_MAP" --url "$REDIS_TARGET"

log "완료. 백업과 변환표는 $WORK 에 있다"
