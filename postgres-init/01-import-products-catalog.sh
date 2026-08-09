#!/bin/bash
set -euo pipefail

DB_USER="${POSTGRES_USER:-postgres}"
DB_NAME="${POSTGRES_DB:-seoulection}"
IMPORT_DIR="${PRODUCT_IMPORT_DIR:-/docker-entrypoint-initdb.d}"

psql \
  --username "$DB_USER" \
  --dbname "$DB_NAME" \
  --set ON_ERROR_STOP=1 \
  --set csv_path="$IMPORT_DIR/product_catalog.csv" <<'SQL'
COPY products_catalog (
    id,
    name,
    category,
    brand,
    thumbnail_url,
    mention_count,
    ad_ratio,
    content,
    products_url_id,
    asin,
    price
) FROM :'csv_path'
  WITH (FORMAT csv, HEADER true);
SQL

echo "products_catalog CSV import completed"
