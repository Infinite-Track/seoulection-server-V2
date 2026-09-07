#!/bin/sh
set -eu

# 초기 볼륨에서는 Postgres entrypoint가, 기존 볼륨에서는 로컬 Postgres의 준비 검사(healthcheck)가 실행한다.
# DB만 생성한다. 테이블과 변경 이력은 각 실행 서비스의 Flyway가 소유한다.
psql --username "${POSTGRES_USER:-postgres}" --dbname postgres --set ON_ERROR_STOP=1 <<'SQL'
SELECT format('CREATE DATABASE %I', name)
FROM (VALUES ('product-db'), ('skin-db'), ('recommendation-db')) AS desired(name)
WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = desired.name)
\gexec
SQL
