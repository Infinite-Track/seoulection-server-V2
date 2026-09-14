#!/bin/sh
set -eu

# 초기 볼륨에서는 Postgres entrypoint가, 기존 볼륨에서는 로컬 Postgres의 준비 검사(healthcheck)가 실행한다.
# DB만 생성한다. 테이블과 변경 이력은 각 실행 서비스의 Flyway가 소유한다.
#
# ⚠️ 목록에 DB를 추가해도 기존 로컬 볼륨을 지울 필요는 없다 — 이 디렉터리는 바인드 마운트라
#    수정이 즉시 보이고, healthcheck가 5초마다 이 스크립트를 다시 돌려 빠진 DB만 만든다.
#    단 docker-compose-local.yml 의 postgres healthcheck 밖(직접 띄운 Postgres 등)에서는 이 경로가 없으니
#    그때는 직접 만든다:
#      docker exec seoulection-v2-local-pg psql -U postgres -c 'CREATE DATABASE "notification-db"'
psql --username "${POSTGRES_USER:-postgres}" --dbname postgres --set ON_ERROR_STOP=1 <<'SQL'
SELECT format('CREATE DATABASE %I', name)
FROM (VALUES ('product-db'), ('skin-db'), ('recommendation-db'), ('notification-db')) AS desired(name)
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = desired.name)
\gexec
SQL
