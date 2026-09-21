#!/usr/bin/env bash
# 로컬 상품 시드용 덤프를 만든다 — V1(seoulection-server)의 로컬/운영 DB에서 상품 데이터를 뽑아
# local-db-init/product-dump.sql 로 쓴다. 이 파일을 product-db-seed 컨테이너가 빈 product-db 에 적재한다.
#
#   ./scripts/export-product-dump.sh                       # V1 로컬 DB(seoulection-local-pg / seoulection)에서
#   SRC_CONTAINER=my-pg SRC_DB=mydb ./scripts/export-product-dump.sh [출력 경로]
#
# 🔴 덤프는 커밋하지 않는다(.gitignore). 운영 데이터가 섞일 수 있고, V1 도 같은 방침이다(postgres-init/README).
#
# pg_dump 를 쓰지 않고 테이블마다 컬럼 목록을 직접 만든다. 이유:
#   · V1 과 V2 의 컬럼이 완전히 같지 않다 — V2 는 confidence·effect_size 를 의도적으로 없앴다(product V11).
#     pg_dump 의 COPY 는 원본 컬럼을 전부 적으므로 그대로는 V2 에 안 들어간다.
#   · pg_dump 가 덧붙이는 setval 은 시퀀스 이름이 같다는 가정에 기댄다. 시퀀스는 적재 쪽(seed-product-db.sh)이 맞춘다.
set -euo pipefail

SRC_CONTAINER="${SRC_CONTAINER:-seoulection-local-pg}"
SRC_DB="${SRC_DB:-seoulection}"
SRC_USER="${SRC_USER:-postgres}"
repo_dir="$(cd "$(dirname "$0")/.." && pwd)"
OUT="${1:-$repo_dir/local-db-init/product-dump.sql}"

# 적재 순서 = FK 의존 순서(부모 먼저). property_definition 은 넣지 않는다 — V2 마이그레이션(V5)이 이미 넣는다.
TABLES=(
  ingredient ingredient_alias ingredient_effect evidence_source
  ingredient_evidence ingredient_evidence_parameter ingredient_property
  ingredient_efficacy_profile ingredient_efficacy_profile_condition ingredient_efficacy_profile_evidence
  products_catalog products_normalized products_url
  product_reviews youtuber_reviews reviews_keyword
  product_ingredient product_efficacies product_ingredient_efficacy
)
# V2 스키마에 없는 컬럼(쉼표로 구분, 테이블 구분 없이 이름으로 뺀다).
DROP_COLUMNS="confidence,effect_size"

src() { docker exec -i "$SRC_CONTAINER" psql -X -U "$SRC_USER" -d "$SRC_DB" -v ON_ERROR_STOP=1 -At "$@"; }

tmp="$(mktemp)"; trap 'rm -f "$tmp"' EXIT
{
  echo "-- seoulection V2 로컬 상품 시드. scripts/export-product-dump.sh 가 생성했다 — 손으로 고치지 말 것."
  echo "-- source: $SRC_CONTAINER/$SRC_DB  generated: $(date -u +%Y-%m-%dT%H:%M:%SZ)"
  echo "SET client_encoding = 'UTF8';"
  echo "SET standard_conforming_strings = on;"
} > "$tmp"

for table in "${TABLES[@]}"; do
  exists="$(src -c "select to_regclass('public.$table') is not null")"
  if [[ "$exists" != "t" ]]; then
    echo "skip $table (원본에 없음)" >&2
    continue
  fi
  columns="$(src -c "
    select string_agg(quote_ident(column_name), ', ' order by ordinal_position)
    from information_schema.columns
    where table_schema = 'public' and table_name = '$table'
      and column_name <> all (string_to_array('$DROP_COLUMNS', ','))")"
  rows="$(src -c "select count(*) from public.$table")"
  {
    echo
    echo "-- $table ($rows rows)"
    echo "COPY public.$table ($columns) FROM stdin;"
    src -c "COPY (SELECT $columns FROM public.$table ORDER BY 1) TO STDOUT"
    echo '\.'
  } >> "$tmp"
  printf '%-40s %s rows\n' "$table" "$rows" >&2
done

mkdir -p "$(dirname "$OUT")"
mv "$tmp" "$OUT"; trap - EXIT
echo "wrote $OUT ($(wc -l < "$OUT" | tr -d ' ') lines)" >&2
