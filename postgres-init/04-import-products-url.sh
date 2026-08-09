#!/bin/bash
set -euo pipefail

DB_USER="${POSTGRES_USER:-postgres}"
DB_NAME="${POSTGRES_DB:-seoulection}"
IMPORT_DIR="${PRODUCT_IMPORT_DIR:-/docker-entrypoint-initdb.d}"

psql \
  --username "$DB_USER" \
  --dbname "$DB_NAME" \
  --set ON_ERROR_STOP=1 \
  --set csv_path="$IMPORT_DIR/products_url.csv" <<'SQL'
COPY products_url (
    id,
    url,
    domain
) FROM :'csv_path'
  WITH (FORMAT csv, HEADER true);

SELECT setval(pg_get_serial_sequence('products_url', 'id'), (SELECT max(id) FROM products_url));
SQL

echo "products_url CSV import completed"
