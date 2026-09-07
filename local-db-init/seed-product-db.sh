#!/bin/bash
set -euo pipefail

DB_USER="${POSTGRES_USER:-postgres}"
DB_NAME="${POSTGRES_DB:-product-db}"

# product-service의 Flyway가 기준 스키마를 만든 뒤에만 데이터를 넣는다.
for _ in $(seq 1 60); do
  table_name="$(psql --username "$DB_USER" --dbname "$DB_NAME" --tuples-only --no-align \
    --command "select to_regclass('public.products_catalog')")"
  if [[ "$table_name" == "products_catalog" ]]; then
    break
  fi
  sleep 1
done

if [[ "$table_name" != "products_catalog" ]]; then
  echo "products_catalog was not created by Flyway" >&2
  exit 1
fi

row_count="$(psql --username "$DB_USER" --dbname "$DB_NAME" --tuples-only --no-align \
  --command "select count(*) from products_catalog")"
if [[ "$row_count" != "0" ]]; then
  echo "product-db already contains $row_count products; skipping seed"
  exit 0
fi

for script in \
  01-import-products-catalog.sh \
  02-import-products-normalized.sh \
  03-import-product-inci-analysis.sh \
  04-import-products-url.sh \
  05-import-product-reviews.sh \
  06-import-youtuber-reviews.sh
do
  "/import/$script"
done

echo "product-service DB CSV import completed"
