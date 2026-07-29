#!/bin/bash
set -euo pipefail

DB_USER="${POSTGRES_USER:-postgres}"
DB_NAME="${POSTGRES_DB:-seoulection}"

psql --username "$DB_USER" --dbname "$DB_NAME" --set ON_ERROR_STOP=1 <<'SQL'
CREATE TABLE IF NOT EXISTS products_catalog (
    id VARCHAR(64) PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    category VARCHAR(255),
    brand VARCHAR(255),
    thumbnail_url VARCHAR(2048),
    mention_count BIGINT,
    ad_ratio NUMERIC(8, 5),
    content TEXT,
    products_url_id BIGINT
);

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

CREATE TABLE IF NOT EXISTS product_inci_analysis (
    product_id VARCHAR(64) PRIMARY KEY
        REFERENCES products_catalog(id) ON DELETE CASCADE,
    ingredients JSONB NOT NULL,
    effects JSONB NOT NULL,
    overall_safety_score NUMERIC(5, 2),
    inci_coverage NUMERIC(5, 4),
    ingredient_source VARCHAR(50),
    schema_version INTEGER NOT NULL DEFAULT 1,
    analyzed_at TIMESTAMPTZ NOT NULL
);

TRUNCATE TABLE
    product_inci_analysis,
    products_normalized,
    products_catalog;
SQL

echo "Product tables created and existing rows removed"
