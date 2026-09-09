#!/bin/bash
set -euo pipefail

DB_USER="${POSTGRES_USER:-postgres}"
DB_NAME="${POSTGRES_DB:-seoulection}"
IMPORT_DIR="${PRODUCT_IMPORT_DIR:-/docker-entrypoint-initdb.d}"

psql \
  --username "$DB_USER" \
  --dbname "$DB_NAME" \
  --set ON_ERROR_STOP=1 \
  --set csv_path="$IMPORT_DIR/product_catalog.csv" <<SQL
CREATE TEMP TABLE products_catalog_import (
    id varchar(64), name text, category text, brand text, thumbnail_url text,
    mention_count bigint, ad_ratio numeric, content text, products_url_id bigint,
    asin varchar(20), price numeric
);
\copy products_catalog_import (id, name, category, brand, thumbnail_url, mention_count, ad_ratio, content, products_url_id, asin, price) FROM '$IMPORT_DIR/product_catalog.csv' WITH (FORMAT csv, HEADER true);

INSERT INTO products_catalog (id,name,category,brand,thumbnail_url,mention_count,ad_ratio,content,asin,price)
SELECT id,name,category,brand,thumbnail_url,mention_count,ad_ratio,content,asin,price
FROM products_catalog_import;
SQL

echo "products_catalog CSV import completed"
