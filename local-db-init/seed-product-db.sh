#!/bin/bash
# product-db 에 로컬 상품 시드를 적재한다 — V1 과 같은 방식: 저장소에는 데이터를 두지 않고, 따로 받은 덤프를 넣는다.
#
#   덤프 만들기:  ./scripts/export-product-dump.sh          (V1 로컬 DB → local-db-init/product-dump.sql)
#   적재:        docker compose -f docker-compose-local.yml up product-db-seed
#
# 순서가 중요하다: product-catalog 의 Flyway 가 스키마를 끝낸 뒤에만 넣는다(compose 의 depends_on: service_healthy).
# 🔴 덤프가 없어도 실패하지 않는다 — 시드는 선택이다. 빈 product-db 로도 서비스는 뜬다.
set -euo pipefail

DB_USER="${POSTGRES_USER:-postgres}"
DB_NAME="${POSTGRES_DB:-product-db}"
DUMP_FILE="${PRODUCT_DUMP_FILE:-/import/product-dump.sql}"

sql() { psql -X --username "$DB_USER" --dbname "$DB_NAME" -v ON_ERROR_STOP=1 "$@"; }

if [[ ! -f "$DUMP_FILE" ]]; then
  echo "상품 시드 덤프가 없다($DUMP_FILE) — 건너뛴다."
  echo "  만들려면 저장소 루트에서: ./scripts/export-product-dump.sh"
  exit 0
fi

# depends_on 이 있어도 한 번 더 본다 — 호스트에서 직접 돌릴 때를 위해서다.
for _ in $(seq 1 60); do
  ready="$(sql --tuples-only --no-align --command \
    "select to_regclass('public.products_catalog') is not null and to_regclass('public.product_ingredient_efficacy') is not null" \
    2>/dev/null || true)"
  [[ "$ready" == "t" ]] && break
  sleep 1
done
if [[ "${ready:-}" != "t" ]]; then
  echo "product-catalog 의 Flyway 가 스키마를 만들지 않았다(products_catalog · product_ingredient_efficacy 없음)" >&2
  exit 1
fi

row_count="$(sql --tuples-only --no-align --command "select count(*) from products_catalog")"
if [[ "$row_count" != "0" ]]; then
  echo "product-db 에 이미 상품 $row_count 개가 있다 — 시드를 건너뛴다."
  echo "  다시 넣으려면 product-db 를 비운 뒤(또는 로컬 볼륨을 지운 뒤) 다시 실행한다."
  exit 0
fi

# 전부 되거나 전부 안 된다(--single-transaction). 절반만 들어간 시드는 원인 찾기가 더 어렵다.
sql --quiet --single-transaction --file "$DUMP_FILE"

sql --quiet <<'SQL'
-- 덤프는 id 를 명시해서 넣으므로 시퀀스가 뒤처진다. 그대로 두면 다음 INSERT 가 기본키 중복으로 죽는다.
-- 시퀀스 이름을 가정하지 않고(serial·identity 가 섞여 있다) 컬럼에서 찾아 맞춘다.
DO $$
DECLARE r record; max_id bigint;
BEGIN
  FOR r IN
    SELECT c.table_name, c.column_name,
           pg_get_serial_sequence(format('%I.%I', c.table_schema, c.table_name), c.column_name) AS seq
    FROM information_schema.columns c
    JOIN information_schema.tables t
      ON t.table_schema = c.table_schema AND t.table_name = c.table_name AND t.table_type = 'BASE TABLE'
    WHERE c.table_schema = 'public'
  LOOP
    CONTINUE WHEN r.seq IS NULL;
    EXECUTE format('SELECT max(%I) FROM public.%I', r.column_name, r.table_name) INTO max_id;
    IF max_id IS NOT NULL THEN
      PERFORM setval(r.seq, max_id, true);
    END IF;
  END LOOP;
END $$;

-- 효능 ↔ 성분 연결이 서로 다른 상품을 잇고 있으면 덤프가 깨진 것이다(V1 bootstrap 과 같은 검사).
DO $$
DECLARE cross_product_links integer;
BEGIN
  SELECT count(*) INTO cross_product_links
  FROM product_ingredient_efficacy link
  JOIN product_ingredient ingredient ON ingredient.id = link.product_ingredient_id
  JOIN product_efficacies efficacy ON efficacy.id = link.product_efficacy_id
  WHERE ingredient.product_id <> efficacy.product_catalog_id;
  IF cross_product_links > 0 THEN
    RAISE EXCEPTION 'product_ingredient_efficacy 에 다른 상품 사이의 연결이 %건 있다', cross_product_links;
  END IF;
END $$;
SQL

sql --tuples-only --no-align --field-separator ' ' --command "
  select 'products_catalog', count(*) from products_catalog
  union all select 'product_ingredient', count(*) from product_ingredient
  union all select 'product_efficacies', count(*) from product_efficacies
  union all select 'reviews_keyword', count(*) from reviews_keyword"
echo "product-db 시드 완료"
