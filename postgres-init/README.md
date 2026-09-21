# postgres-init

로컬 Postgres 컨테이너가 서비스별 DB 를 만드는 스크립트 하나만 있다.

- `00-00-create-service-databases.sh` — `identity-db`·`product-db`·`skin-db`·`recommendation-db`·`notification-db` 를
  없으면 만든다. **DB 만** 만든다. 테이블과 변경 이력은 각 서비스의 Flyway 가 소유한다.

## 상품 데이터는 여기 없다

2026-09-21 이전에는 이 디렉터리에 상품 CSV 6개와 임포트 스크립트가 있었다. V1(seoulection-server)과 같은 방식으로 바꿨다:
**저장소에는 데이터를 두지 않고, 따로 만든 덤프를 적재한다.**

```sh
# 1. V1 로컬 DB(seoulection-local-pg)에서 덤프를 만든다 → local-db-init/product-dump.sql (gitignore)
./scripts/export-product-dump.sh

# 2. product-catalog 의 Flyway 가 끝난 뒤 빈 product-db 에 적재한다
docker compose -f docker-compose-local.yml up product-db-seed
```

덤프가 없으면 시드는 조용히 건너뛴다 — 빈 `product-db` 로도 서비스는 뜬다.
자세한 것은 `local-db-init/seed-product-db.sh` 와 `scripts/export-product-dump.sh` 의 머리 주석 참조.
