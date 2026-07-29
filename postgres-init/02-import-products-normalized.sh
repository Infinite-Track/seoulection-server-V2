#!/bin/bash
set -euo pipefail

DB_USER="${POSTGRES_USER:-postgres}"
DB_NAME="${POSTGRES_DB:-seoulection}"
IMPORT_DIR="${PRODUCT_IMPORT_DIR:-/docker-entrypoint-initdb.d}"

psql \
  --username "$DB_USER" \
  --dbname "$DB_NAME" \
  --set ON_ERROR_STOP=1 \
  --set csv_path="$IMPORT_DIR/products_normalized.csv" <<'SQL'
COPY products_normalized (
    product_id,
    dark_circle,
    wrinkle,
    oily_intensity,
    pores,
    blackhead,
    acne,
    sensitivity,
    melanin,
    water,
    rough,
    red_spot,
    skin_type_dry,
    skin_type_combination,
    skin_type_normal,
    skin_type_oily,
    allergen_risk,
    pregnancy_risk,
    comedogenicity_risk,
    fragrance_risk,
    irritancy_risk,
    summarized_at
) FROM :'csv_path'
  WITH (FORMAT csv, HEADER true);
SQL

echo "products_normalized CSV import completed"
