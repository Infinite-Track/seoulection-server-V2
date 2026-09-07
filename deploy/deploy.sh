#!/usr/bin/env bash
#
# EC2 운영 배포. GitHub Actions가 SSM Send-Command로 호출한다(수동 실행도 가능).
#
# ⚠️ 이 스크립트는 git 조작을 하지 않는다. 호출부(SSM 명령)가 저장소를 먼저 origin/main으로 맞추고
#    "그렇게 갱신된" 이 파일을 실행한다. 스크립트가 자기 자신을 갱신하는 순서를 피하려고 나눴다.
#
# 사용법:
#   ./deploy/deploy.sh sha-e45e3ef sha-a1b2c3d  # api/recommendation 이미지 태그
#   ./deploy/deploy.sh                         # 각 서비스의 마지막 커밋으로 자동 계산
#
# 하는 일: 백업(실패 시 중단) → 두 태그 교체 → pull → up -d --wait → 실패하면 이전 태그로 롤백
#
# 🔴 자동 롤백은 이미지만 되돌린다. ddl-auto=update가 이미 적용한 DDL은 되돌리지 않는다.
#    (옛 코드는 여분 컬럼을 무시하므로 대체로 무해하지만 보장은 아니다.)
#    그래서 백업이 이 스크립트에서 가장 중요한 단계다 — 실패하면 배포를 진행하지 않는다.
#
set -euo pipefail

cd "$(dirname "$(readlink -f "$0")")/.."   # 저장소 루트 = compose 파일 위치
REPO_ROOT="$PWD"

COMPOSE_FILE="docker-compose-prod.yml"
ENV_FILE=".env"
WAIT_TIMEOUT="${WAIT_TIMEOUT:-180}"

# ⚠️ 락은 저장소 안에 둔다(gitignore 대상). /var/lock 은 root 소유라 ec2-user로는 쓸 수 없다.
#    이 스크립트는 root가 아니라 저장소 소유자로 돌아야 한다 — root로 돌리면 sed -i 가
#    .env 를 root 소유로 바꿔놓아 나중에 손으로 편집할 수 없게 된다.
LOCK_FILE="${REPO_ROOT}/.deploy.lock"

# admin-server는 일부러 제외한다 — 지금 운영에서 띄우지 않고 있고 GHCR 이미지 존재도 미확인이다.
# 여기에 넣으면 없는 이미지를 pull하다 배포 전체가 실패한다. 어드민을 켤 때 명시적으로 추가할 것.
# ⚠️ caddy 를 빠뜨리면 배포 때 HTTPS 가 안 뜬다 — up -d 는 여기 적힌 서비스만 기동하고,
#    8080 은 이제 퍼블리시하지 않으므로 그 순간 외부에서 닿을 경로가 하나도 없어진다.
#    (롤백 경로도 같은 배열을 쓰므로 여기 없으면 롤백해도 안 살아난다.)
SERVICES=(postgres mongo redis recommendation-server api-server caddy)

log()  { printf '[deploy %s] %s\n' "$(date -u +%H:%M:%S)" "$*"; }
fail() { printf '[deploy ERROR] %s\n' "$*" >&2; exit 1; }
compose() { docker compose -f "$COMPOSE_FILE" "$@"; }

# ── 중복 실행 차단. 배포가 연달아 트리거되면 두 프로세스가 같은 .env를 고친다.
exec 9>"$LOCK_FILE"
flock -n 9 || fail "다른 배포가 진행 중이다(락: $LOCK_FILE). 중단한다."

# ── 배포 대상 태그
TAG="${1:-}"
REC_TAG="${2:-}"
if [ -z "$TAG" ]; then
  # compose·문서만 바꾼 커밋에는 새 이미지가 없다.
  # 그래서 HEAD가 아니라 "api-server/ 를 건드린 마지막 커밋"으로 태그를 구한다.
  # --abbrev=7 을 명시하는 이유: docker/metadata-action의 format=short 가 7자리다.
  #   git의 %h 기본 축약 길이는 저장소가 커지면 8자리 이상으로 늘어나 태그가 안 맞는다.
  SHORT=$(git log -1 --abbrev=7 --format=%h -- api-server/) || fail "커밋을 찾을 수 없다."
  [ -n "$SHORT" ] || fail "api-server/ 를 건드린 커밋이 없다."
  TAG="sha-${SHORT}"
  log "태그 자동 계산: $TAG"
fi
if [ -z "$REC_TAG" ]; then
  REC_SHORT=$(git log -1 --abbrev=7 --format=%h -- services/recommendation-service/) || fail "추천 서버 커밋을 찾을 수 없다."
  [ -n "$REC_SHORT" ] || fail "services/recommendation-service/ 를 건드린 커밋이 없다."
  REC_TAG="sha-${REC_SHORT}"
  log "추천 서버 태그 자동 계산: $REC_TAG"
fi

# ── .env 확인
[ -f "$ENV_FILE" ] || fail "$REPO_ROOT/$ENV_FILE 이 없다. .env.example을 복사해 값을 채울 것."
for k in POSTGRES_PASSWORD JWT_SECRET AILABTOOLS_API_KEY API_IMAGE_TAG RECOMMENDATION_IMAGE_TAG ADMIN_IMAGE_TAG; do
  grep -qE "^${k}=." "$ENV_FILE" || fail "$ENV_FILE 에 ${k} 가 없거나 비어 있다."
done

PREV_TAG=$(grep -E '^API_IMAGE_TAG=' "$ENV_FILE" | head -1 | cut -d= -f2-)
PREV_REC_TAG=$(grep -E '^RECOMMENDATION_IMAGE_TAG=' "$ENV_FILE" | head -1 | cut -d= -f2-)
log "현재 api=$PREV_TAG recommendation=$PREV_REC_TAG → 배포 api=$TAG recommendation=$REC_TAG"

# ── 백업 (실패하면 배포하지 않는다)
log "배포 전 백업 시작"
./deploy/backup.sh || fail "백업이 실패했다 — 배포를 진행하지 않는다."

# ── 태그 교체 후 배포
rollback() {
  printf '[deploy ROLLBACK] %s\n' "$1" >&2
  sed -i "s|^API_IMAGE_TAG=.*|API_IMAGE_TAG=${PREV_TAG}|" "$ENV_FILE"
  sed -i "s|^RECOMMENDATION_IMAGE_TAG=.*|RECOMMENDATION_IMAGE_TAG=${PREV_REC_TAG}|" "$ENV_FILE"
  # 로컬에 옛 이미지가 남아 있는 게 보통이지만, prune 되었을 수 있으니 pull을 시도한다.
  compose pull api-server recommendation-server || printf '[deploy ROLLBACK] 옛 이미지 pull 실패 — 로컬 캐시에 기대한다\n' >&2
  if compose up -d --wait --wait-timeout "$WAIT_TIMEOUT" "${SERVICES[@]}"; then
    printf '[deploy ROLLBACK] %s 로 복귀 성공. 배포는 실패로 처리한다.\n' "$PREV_TAG" >&2
    exit 1
  fi
  printf '[deploy FATAL] 롤백까지 실패했다. 수동 개입이 필요하다. 백업: /var/backups/seoulection\n' >&2
  exit 2
}

sed -i "s|^API_IMAGE_TAG=.*|API_IMAGE_TAG=${TAG}|" "$ENV_FILE"
grep -qE "^API_IMAGE_TAG=${TAG}$" "$ENV_FILE" || fail "$ENV_FILE 태그 교체가 반영되지 않았다."
sed -i "s|^RECOMMENDATION_IMAGE_TAG=.*|RECOMMENDATION_IMAGE_TAG=${REC_TAG}|" "$ENV_FILE"
grep -qE "^RECOMMENDATION_IMAGE_TAG=${REC_TAG}$" "$ENV_FILE" || fail "$ENV_FILE 추천 서버 태그 교체가 반영되지 않았다."

log "이미지 pull"
compose pull api-server recommendation-server || rollback "pull 실패 — GHCR 이미지가 없을 수 있다."

# --wait 는 compose healthcheck가 통과할 때까지 기다린다. api-server의 healthcheck는
# 8080 포트가 열렸는지를 본다(actuator가 없어서다) — 스프링은 컨텍스트 초기화를 마친 뒤
# 포트를 열므로 "기동 성공"의 쓸 만한 근사치다.
log "컨테이너 기동 (healthcheck 최대 ${WAIT_TIMEOUT}초 대기)"
compose up -d --wait --wait-timeout "$WAIT_TIMEOUT" "${SERVICES[@]}" \
  || rollback "기동 또는 healthcheck 실패."

log "배포 완료: api $PREV_TAG → $TAG, recommendation $PREV_REC_TAG → $REC_TAG (커밋 $(git rev-parse --short=7 HEAD))"
compose ps --format 'table {{.Service}}\t{{.Status}}'
