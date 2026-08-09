#!/bin/bash
set -euo pipefail

DB_USER="${POSTGRES_USER:-postgres}"
DB_NAME="${POSTGRES_DB:-seoulection}"
IMPORT_DIR="${PRODUCT_IMPORT_DIR:-/docker-entrypoint-initdb.d}"

psql \
  --username "$DB_USER" \
  --dbname "$DB_NAME" \
  --set ON_ERROR_STOP=1 \
  --set csv_path="$IMPORT_DIR/product_reviews.csv" <<'SQL'
COPY product_reviews (
    product_id,
    brand,
    product_name,
    category,
    positive_raw,
    negative_raw,
    functional_cosmetic_status,
    positive_tag,
    positive_tag_count,
    negative_tag,
    negative_tag_count
) FROM :'csv_path'
  WITH (FORMAT csv, HEADER true);
SQL

echo "product_reviews CSV import completed"
