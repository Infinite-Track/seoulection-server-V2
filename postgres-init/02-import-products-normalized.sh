#!/bin/bash
set -euo pipefail

DB_USER="${POSTGRES_USER:-postgres}"
DB_NAME="${POSTGRES_DB:-seoulection}"

psql --username "$DB_USER" --dbname "$DB_NAME" --set ON_ERROR_STOP=1 <<'SQL'
CREATE TABLE IF NOT EXISTS products_normalized (
    product_id VARCHAR(64) PRIMARY KEY,
    dark_circle NUMERIC(8, 3) NOT NULL,
    wrinkle NUMERIC(8, 3) NOT NULL,
    oily_intensity NUMERIC(8, 3) NOT NULL,
    pores NUMERIC(8, 3) NOT NULL,
    blackhead NUMERIC(8, 3) NOT NULL,
    acne NUMERIC(8, 3) NOT NULL,
    sensitivity NUMERIC(8, 3) NOT NULL,
    melanin NUMERIC(8, 3) NOT NULL,
    water NUMERIC(8, 3) NOT NULL,
    rough NUMERIC(8, 3) NOT NULL,
    red_spot NUMERIC(8, 3) NOT NULL,
    skin_type_dry NUMERIC(8, 3) NOT NULL,
    skin_type_combination NUMERIC(8, 3) NOT NULL,
    skin_type_normal NUMERIC(8, 3) NOT NULL,
    skin_type_oily NUMERIC(8, 3) NOT NULL,
    allergen_risk NUMERIC(8, 3) NOT NULL,
    pregnancy_risk NUMERIC(8, 3) NOT NULL,
    comedogenicity_risk NUMERIC(8, 3) NOT NULL,
    fragrance_risk NUMERIC(8, 3) NOT NULL,
    irritancy_risk NUMERIC(8, 3) NOT NULL,
    summarized_at TIMESTAMP(6) WITH TIME ZONE NOT NULL
);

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
) FROM '/docker-entrypoint-initdb.d/products_normalized.csv'
  WITH (FORMAT csv, HEADER true);
SQL

echo "products_normalized CSV import completed"
