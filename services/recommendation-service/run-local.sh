#!/bin/sh
set -eu

service_dir=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
repo_dir=$(CDPATH= cd -- "$service_dir/../.." && pwd)

if [ ! -f "$repo_dir/.env" ]; then
    echo "저장소 루트 .env에 JWT_SECRET을 설정하세요." >&2
    exit 1
fi

set -a
. "$repo_dir/.env"
: "${JWT_SECRET:?루트 .env에 JWT_SECRET을 설정하세요}"
shared_jwt_secret=$JWT_SECRET
if [ -f "$service_dir/.env.local" ]; then
    . "$service_dir/.env.local"
fi
# 서비스별 파일에 이전 키가 남아 있어도 루트의 공통 키를 사용한다.
JWT_SECRET=$shared_jwt_secret
unset shared_jwt_secret
set +a

cd "$service_dir"
"${PYTHON_BIN:-python3}" -m app.migrate
exec "${PYTHON_BIN:-python3}" -m uvicorn app.main:app --host 127.0.0.1 --port "${RECOMMENDATION_HTTP_PORT:-8000}" "$@"
