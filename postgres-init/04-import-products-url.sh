#!/bin/bash
set -euo pipefail

DB_USER="${POSTGRES_USER:-postgres}"
DB_NAME="${POSTGRES_DB:-seoulection}"
IMPORT_DIR="${PRODUCT_IMPORT_DIR:-/docker-entrypoint-initdb.d}"

psql \
  --username "$DB_USER" \
  --dbname "$DB_NAME" \
  --set ON_ERROR_STOP=1 \
  --set csv_path="$IMPORT_DIR/products_url.csv" <<SQL
CREATE TEMP TABLE products_url_import (id bigint, url text, domain varchar(255));
\copy products_url_import (id, url, domain) FROM '$IMPORT_DIR/products_url.csv' WITH (FORMAT csv, HEADER true);
INSERT INTO products_url (id, url, domain, product_id)
SELECT u.id, u.url, u.domain,
       (SELECT p.id FROM products_catalog p
        WHERE p.asin = (regexp_match(u.url, '/dp/([^/?]+)'))[1]
        LIMIT 1)
FROM products_url_import u;

SELECT setval(pg_get_serial_sequence('products_url', 'id'), (SELECT max(id) FROM products_url));
SQL

echo "products_url CSV import completed"
