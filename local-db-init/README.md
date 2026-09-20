# local-db-init

로컬 Postgres 를 준비하는 것 전부 — **DB 를 만들고, 상품 시드를 넣는다.**
(2026-09-21 이전에는 `postgres-init/`(DB 생성·옛 CSV 시드)과 `local-db-init/`(시드 실행)과 `scripts/`(덤프 내보내기)로 나뉘어 있었다.)

| 파일 | 역할 |
| --- | --- |
| `create-service-databases.sh` | Postgres 컨테이너가 `identity-db`·`product-db`·`skin-db`·`recommendation-db`·`notification-db` 를 없으면 만든다. **DB 만** 만든다 — 테이블과 변경 이력은 각 서비스의 Flyway 가 소유한다. compose 의 healthcheck 가 반복 실행하므로 기존 볼륨에도 빠진 DB 가 생긴다. |
| `product-seed.sh export` | 호스트에서 실행. V1(seoulection-server)의 DB 에서 성분 사전 + 상품 데이터를 뽑아 `product-dump.sql` 을 만든다. |
| `product-seed.sh load` | compose 의 `product-db-seed` 가 실행. product-catalog 의 Flyway 가 끝난 뒤, `product-db` 가 비어 있을 때만 덤프를 적재하고 시퀀스를 맞춘다. 단일 트랜잭션. |
| `product-dump.sql` | 적재할 덤프. **커밋하지 않는다**(.gitignore) — 운영 데이터가 섞일 수 있고 V1 도 같은 방침이다. 없으면 시드를 건너뛴다. |

```sh
./local-db-init/product-seed.sh export                              # V1 로컬 DB(seoulection-local-pg) → product-dump.sql
docker compose -f docker-compose-local.yml up product-db-seed        # 적재(이미 데이터가 있으면 건너뜀)
```

원본 DB 를 바꾸려면 `SRC_CONTAINER` · `SRC_DB` · `SRC_USER` 를 준다. 다시 넣으려면 `product-db` 를 비우거나
로컬 볼륨(`local-pgdata-v3`)을 지운 뒤 다시 실행한다.

덤프에 들어가는 것: 성분 사전(ingredient 계열 10개 테이블)과 상품 데이터(products_catalog · products_normalized ·
products_url · product_reviews · youtuber_reviews · reviews_keyword · product_ingredient · product_efficacies ·
product_ingredient_efficacy). `property_definition` 은 V2 마이그레이션이 이미 넣으므로 뺀다.
V2 가 의도적으로 없앤 컬럼(`confidence` · `effect_size`)은 내보낼 때 제외한다.
