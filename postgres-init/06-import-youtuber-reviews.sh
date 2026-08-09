#!/bin/bash
set -euo pipefail

DB_USER="${POSTGRES_USER:-postgres}"
DB_NAME="${POSTGRES_DB:-seoulection}"
IMPORT_DIR="${PRODUCT_IMPORT_DIR:-/docker-entrypoint-initdb.d}"

psql \
  --username "$DB_USER" \
  --dbname "$DB_NAME" \
  --set ON_ERROR_STOP=1 \
  --set csv_path="$IMPORT_DIR/youtuber_reviews.csv" <<'SQL'
COPY youtuber_reviews (
    id,
    product_id,
    youtuber_name,
    video_url,
    ad_likelihood,
    review
) FROM :'csv_path'
  WITH (FORMAT csv, HEADER true);
SQL

echo "youtuber_reviews CSV import completed"
