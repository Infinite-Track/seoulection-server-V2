# local-db-init

로컬 `product-db` 에 상품 시드를 넣는다. `postgres-init/` 이 **DB 를 만든다**면 여기는 **데이터를 넣는다.**

| 파일 | 역할 |
| --- | --- |
| `seed-product-db.sh` | compose 의 `product-db-seed` 가 실행한다. product-catalog 의 Flyway 가 끝난 뒤, `product-db` 가 비어 있을 때만 덤프를 적재하고 시퀀스를 맞춘다. 전부 되거나 전부 안 된다(단일 트랜잭션). |
| `product-dump.sql` | 적재할 덤프. **커밋하지 않는다**(.gitignore) — `./scripts/export-product-dump.sh` 로 만든다. 없으면 시드를 건너뛴다. |

```sh
./scripts/export-product-dump.sh                                   # V1 로컬 DB → product-dump.sql
docker compose -f docker-compose-local.yml up product-db-seed       # 적재(이미 데이터가 있으면 건너뜀)
```

다시 넣으려면 `product-db` 를 비우거나 로컬 볼륨(`local-pgdata-v3`)을 지운 뒤 다시 실행한다.

덤프에 들어가는 것: 성분 사전(ingredient 계열 10개 테이블)과 상품 데이터(products_catalog · products_normalized ·
products_url · product_reviews · youtuber_reviews · reviews_keyword · product_ingredient · product_efficacies ·
product_ingredient_efficacy). `property_definition` 은 V2 마이그레이션이 이미 넣으므로 뺀다.
V2 가 의도적으로 없앤 컬럼(`confidence` · `effect_size`)은 내보낼 때 제외한다.
