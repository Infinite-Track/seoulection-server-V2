#!/bin/bash
# 로컬 product-db 의 상품 시드 — 덤프를 **만들고**(export) **넣는다**(load). V1 과 같은 방식: 저장소에는 데이터를 두지 않는다.
#
#   ./local-db-init/product-seed.sh export [출력경로]   호스트에서. V1 DB → local-db-init/product-dump.sql (gitignore)
#   product-seed.sh load                                 compose 의 product-db-seed 가 컨테이너 안에서 실행한다
#
#   # 보통은 이 두 줄이면 된다
#   ./local-db-init/product-seed.sh export
#   docker compose -f docker-compose-local.yml up product-db-seed
#
# export — V1(seoulection-server)의 DB 에서 성분 사전 + 상품 데이터를 뽑는다.
#   기본 원본은 V1 로컬 DB 다. 바꾸려면 SRC_CONTAINER · SRC_DB · SRC_USER 를 준다.
#   pg_dump 를 쓰지 않고 테이블마다 컬럼 목록을 직접 만든다:
#     · V1 과 V2 의 컬럼이 완전히 같지 않다 — V2 는 confidence·effect_size 를 의도적으로 없앴다(product V11).
#       pg_dump 의 COPY 는 원본 컬럼을 전부 적으므로 그대로는 V2 에 안 들어간다.
#     · pg_dump 가 덧붙이는 setval 은 시퀀스 이름이 같다는 가정에 기댄다. 시퀀스는 load 가 맞춘다.
#   🔴 덤프는 커밋하지 않는다(.gitignore). 운영 데이터가 섞일 수 있고 V1 도 같은 방침이다.
#
# load — product-catalog 의 Flyway 가 끝난 뒤, product-db 가 비어 있을 때만 덤프를 적재한다.
#   전부 되거나 전부 안 된다(단일 트랜잭션). 덤프가 없으면 건너뛴다(exit 0) — 시드는 선택이다.
set -euo pipefail

script_dir="$(cd "$(dirname "$0")" && pwd)"

export_dump() {
  SRC_CONTAINER="${SRC_CONTAINER:-seoulection-local-pg}"
  SRC_DB="${SRC_DB:-seoulection}"
  SRC_USER="${SRC_USER:-postgres}"
  OUT="${1:-$script_dir/product-dump.sql}"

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
    echo "-- seoulection V2 로컬 상품 시드. local-db-init/product-seed.sh export 가 생성했다 — 손으로 고치지 말 것."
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
}

load_dump() {
  DB_USER="${POSTGRES_USER:-postgres}"
  DB_NAME="${POSTGRES_DB:-product-db}"
  DUMP_FILE="${PRODUCT_DUMP_FILE:-/import/product-dump.sql}"

  sql() { psql -X --username "$DB_USER" --dbname "$DB_NAME" -v ON_ERROR_STOP=1 "$@"; }

  if [[ ! -f "$DUMP_FILE" ]]; then
    echo "상품 시드 덤프가 없다($DUMP_FILE) — 건너뛴다."
    echo "  만들려면 저장소 루트에서: ./local-db-init/product-seed.sh export"
    exit 0
  fi

  # depends_on 이 있어도 한 번 더 본다 — 호스트에서 직접 돌릴 때를 위해서다.
  for _ in $(seq 1 60); do
    ready="$(sql --tuples-only --no-align --command \
      "select to_regclass('public.products_catalog') is not null and to_regclass('public.product_ingredient_efficacy') is not null" \
      2>/dev/null || true)"
    [[ "$ready" == "t" ]] && break
    sleep 1
  done
  if [[ "${ready:-}" != "t" ]]; then
    echo "product-catalog 의 Flyway 가 스키마를 만들지 않았다(products_catalog · product_ingredient_efficacy 없음)" >&2
    exit 1
  fi

  row_count="$(sql --tuples-only --no-align --command "select count(*) from products_catalog")"
  if [[ "$row_count" != "0" ]]; then
    echo "product-db 에 이미 상품 $row_count 개가 있다 — 시드를 건너뛴다."
    echo "  다시 넣으려면 product-db 를 비운 뒤(또는 로컬 볼륨을 지운 뒤) 다시 실행한다."
    exit 0
  fi

  # 전부 되거나 전부 안 된다(--single-transaction). 절반만 들어간 시드는 원인 찾기가 더 어렵다.
  sql --quiet --single-transaction --file "$DUMP_FILE"

  sql --quiet <<'SQL'
  -- 덤프는 id 를 명시해서 넣으므로 시퀀스가 뒤처진다. 그대로 두면 다음 INSERT 가 기본키 중복으로 죽는다.
  -- 시퀀스 이름을 가정하지 않고(serial·identity 가 섞여 있다) 컬럼에서 찾아 맞춘다.
  DO $$
  DECLARE r record; max_id bigint;
  BEGIN
    FOR r IN
      SELECT c.table_name, c.column_name,
             pg_get_serial_sequence(format('%I.%I', c.table_schema, c.table_name), c.column_name) AS seq
      FROM information_schema.columns c
      JOIN information_schema.tables t
        ON t.table_schema = c.table_schema AND t.table_name = c.table_name AND t.table_type = 'BASE TABLE'
      WHERE c.table_schema = 'public'
    LOOP
      CONTINUE WHEN r.seq IS NULL;
      EXECUTE format('SELECT max(%I) FROM public.%I', r.column_name, r.table_name) INTO max_id;
      IF max_id IS NOT NULL THEN
        PERFORM setval(r.seq, max_id, true);
      END IF;
    END LOOP;
  END $$;

  -- 효능 ↔ 성분 연결이 서로 다른 상품을 잇고 있으면 덤프가 깨진 것이다(V1 bootstrap 과 같은 검사).
  DO $$
  DECLARE cross_product_links integer;
  BEGIN
    SELECT count(*) INTO cross_product_links
    FROM product_ingredient_efficacy link
    JOIN product_ingredient ingredient ON ingredient.id = link.product_ingredient_id
    JOIN product_efficacies efficacy ON efficacy.id = link.product_efficacy_id
    WHERE ingredient.product_id <> efficacy.product_catalog_id;
    IF cross_product_links > 0 THEN
      RAISE EXCEPTION 'product_ingredient_efficacy 에 다른 상품 사이의 연결이 %건 있다', cross_product_links;
    END IF;
  END $$;
SQL

  sql --tuples-only --no-align --field-separator ' ' --command "
    select 'products_catalog', count(*) from products_catalog
    union all select 'product_ingredient', count(*) from product_ingredient
    union all select 'product_efficacies', count(*) from product_efficacies
    union all select 'reviews_keyword', count(*) from reviews_keyword"
  echo "product-db 시드 완료"
}

case "${1:-}" in
  export) shift; export_dump "$@" ;;
  load)   shift; load_dump "$@" ;;
  *) echo "usage: $0 export [출력경로] | load" >&2; exit 2 ;;
esac
