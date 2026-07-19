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

COPY products_catalog (
    id,
    name,
    category,
    brand,
    thumbnail_url,
    mention_count,
    ad_ratio,
    content,
    products_url_id
) FROM '/docker-entrypoint-initdb.d/product_catalog.csv'
  WITH (FORMAT csv, HEADER true);
SQL

echo "products_catalog CSV import completed"
