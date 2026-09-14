#!/bin/sh
set -eu

service_dir=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
repo_dir=$(CDPATH= cd -- "$service_dir/../.." && pwd)

# 루트 .env 는 공통 키(SERVICE_API_KEY)를 위해 읽는다. JWT_SECRET 은 필요 없다 —
# header 모드라 토큰을 검증하지 않고 게이트웨이가 붙인 신원 헤더를 믿는다(app/core/auth.py).
set -a
if [ -f "$repo_dir/.env" ]; then
    . "$repo_dir/.env"
fi
if [ -f "$service_dir/.env.local" ]; then
    . "$service_dir/.env.local"
fi
set +a

cd "$service_dir"
"${PYTHON_BIN:-python3}" -m app.migrate
# ⚠️ 127.0.0.1 에만 바인딩한다 — 신원 헤더를 믿으므로 외부에서 직접 닿으면 헤더 위조가 된다.
exec "${PYTHON_BIN:-python3}" -m uvicorn app.main:app --host 127.0.0.1 --port "${RECOMMENDATION_HTTP_PORT:-8000}" "$@"
