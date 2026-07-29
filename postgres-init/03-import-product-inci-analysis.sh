#!/bin/bash
set -euo pipefail

DB_USER="${POSTGRES_USER:-postgres}"
DB_NAME="${POSTGRES_DB:-seoulection}"
IMPORT_DIR="${PRODUCT_IMPORT_DIR:-/docker-entrypoint-initdb.d}"

psql \
  --username "$DB_USER" \
  --dbname "$DB_NAME" \
  --set ON_ERROR_STOP=1 \
  --set csv_path="$IMPORT_DIR/product_inci_analysis.csv" <<'SQL'
COPY product_inci_analysis (
    product_id,
    ingredients,
    effects,
    overall_safety_score,
    inci_coverage,
    ingredient_source,
    schema_version,
    analyzed_at
) FROM :'csv_path'
  WITH (FORMAT csv, HEADER true);
SQL

echo "product_inci_analysis CSV import completed"
