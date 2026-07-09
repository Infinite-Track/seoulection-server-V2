#!/bin/bash
set -e

DB_NAME="seoulection"
COLLECTION_NAME="products_normalized"
FILE_PATH="/docker-entrypoint-initdb.d/products_normalized.json"

if [ ! -f "$FILE_PATH" ]; then
  echo "[mongo-init] $FILE_PATH not found. Skip $COLLECTION_NAME import."
  exit 0
fi

mongoimport \
  --db "$DB_NAME" \
  --collection "$COLLECTION_NAME" \
  --file "$FILE_PATH" \
  --jsonArray \
  --drop

echo "[mongo-init] Imported $FILE_PATH into $DB_NAME.$COLLECTION_NAME."
