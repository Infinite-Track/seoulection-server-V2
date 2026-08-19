-- 상품 카탈로그를 53개(한국 브랜드) → 102개 버전으로 교체한다.
--
-- 🔴 이 마이그레이션이 필요한 이유 — 두 카탈로그는 같은 제품에 다른 id를 준다.
--    구 id는 ASIN 알파벳순, 신 id는 브랜드명순으로 매겨져서 공통 53개 중 id가
--    우연히 겹치는 건 3개(60·65·76)뿐이다. 카탈로그만 갈아끼우면 사용자 데이터가
--    조용히 다른 제품을 가리킨다 — 운영 스키마에는 products_catalog를 참조하는
--    외래키가 하나도 없어서 DB가 막아주지 않는다.
--
--      예) 아누아 어성초 토너: 구 15 → 신 11
--          그런데 신 15는 바이오던스 마스크다. 변환하지 않으면 그 제품을 찜한
--          사용자의 찜 목록에 바이오던스가 뜬다.
--
-- 변환의 축은 ASIN이다. 두 카탈로그 모두 ASIN을 갖고 있고 53개가 1:1로 붙는다.
-- 파일에 박아둔 매핑표 대신 DB의 실제 asin으로 조인해서 만든다 — 운영 상태와
-- 어긋난 표를 그대로 적용하는 사고를 막기 위해서다.
--
-- 실행: migrate_catalog_102.sh 가 CSV를 컨테이너에 넣고 이 파일을 psql에 먹인다.
--       단일 트랜잭션이라 가드에 걸리면 아무것도 바뀌지 않는다.

\set ON_ERROR_STOP on

BEGIN;

-- ---------------------------------------------------------------------------
-- 1. 새 카탈로그를 스테이징으로 적재
-- ---------------------------------------------------------------------------
create temporary table staging_catalog (
    id varchar(64), name varchar(255), category varchar(255), brand varchar(255),
    thumbnail_url varchar(2048), mention_count bigint, ad_ratio numeric(8,5),
    content text, products_url_id bigint, asin varchar(20), price numeric(10,2)
) on commit drop;

create temporary table staging_url (
    id bigint, url text, domain varchar(255)
) on commit drop;

create temporary table staging_normalized (
    product_id varchar(64),
    dark_circle numeric(8,3), wrinkle numeric(8,3), oily_intensity numeric(8,3),
    pores numeric(8,3), blackhead numeric(8,3), acne numeric(8,3),
    sensitivity numeric(8,3), melanin numeric(8,3), water numeric(8,3),
    rough numeric(8,3), red_spot numeric(8,3), skin_type_dry numeric(8,3),
    skin_type_combination numeric(8,3), skin_type_normal numeric(8,3),
    skin_type_oily numeric(8,3), allergen_risk numeric(8,3),
    pregnancy_risk numeric(8,3), comedogenicity_risk numeric(8,3),
    fragrance_risk numeric(8,3), irritancy_risk numeric(8,3),
    summarized_at timestamptz
) on commit drop;

create temporary table staging_inci (
    product_id varchar(64), ingredients jsonb, effects jsonb,
    overall_safety_score numeric(5,2), inci_coverage numeric(5,4),
    ingredient_source varchar(50), schema_version integer, analyzed_at timestamptz
) on commit drop;

create temporary table staging_reviews (
    product_id varchar(64), brand varchar(255), product_name varchar(255),
    category varchar(50), positive_raw text, negative_raw text,
    functional_cosmetic_status varchar(50), positive_tag varchar(100),
    positive_tag_count integer, negative_tag varchar(100), negative_tag_count integer
) on commit drop;

create temporary table staging_youtuber (
    id bigint, product_id varchar(64), youtuber_name varchar(255),
    video_url varchar(2048), ad_likelihood numeric(4,3), review text
) on commit drop;

\copy staging_catalog    from '/tmp/catalog102/product_catalog.csv'       with (format csv, header true)
\copy staging_url        from '/tmp/catalog102/products_url.csv'          with (format csv, header true)
\copy staging_normalized from '/tmp/catalog102/products_normalized.csv'   with (format csv, header true)
\copy staging_inci       from '/tmp/catalog102/product_inci_analysis.csv' with (format csv, header true)
\copy staging_reviews    from '/tmp/catalog102/product_reviews.csv'       with (format csv, header true)
\copy staging_youtuber   from '/tmp/catalog102/youtuber_reviews.csv'      with (format csv, header true)

-- ---------------------------------------------------------------------------
-- 2. 구 id → 신 id 변환표
-- ---------------------------------------------------------------------------
create temporary table id_map on commit drop as
select old.id as old_id, new.id as new_id, old.asin
  from products_catalog old
  join staging_catalog new on new.asin = old.asin;

create unique index on id_map (old_id);

-- ---------------------------------------------------------------------------
-- 3. 가드 — 하나라도 어긋나면 전부 롤백
-- ---------------------------------------------------------------------------
do $$
declare
    live_total int; live_asin int; live_distinct int; mapped int;
    stage_total int; stage_distinct int; collisions int;
begin
    select count(*), count(asin), count(distinct asin)
      into live_total, live_asin, live_distinct from products_catalog;

    if live_asin <> live_total then
        raise exception 'asin이 비어 있는 제품이 있다 (전체 %, asin %). 조인이 그 제품을 빠뜨려 사용자 데이터가 구 id로 남는다.',
            live_total, live_asin;
    end if;
    if live_distinct <> live_total then
        raise exception 'asin이 중복이다 (전체 %, 고유 %). 한 구 id에 신 id가 여러 개 붙는다.',
            live_total, live_distinct;
    end if;

    select count(*), count(distinct asin) into stage_total, stage_distinct
      from staging_catalog;
    if stage_distinct <> stage_total then
        raise exception '새 카탈로그의 asin이 중복이다 (전체 %, 고유 %)', stage_total, stage_distinct;
    end if;

    select count(*) into mapped from id_map;
    if mapped <> live_total then
        raise exception '새 카탈로그에 매칭되지 않은 기존 제품 %개. 사라지는 제품이 있으면 이 스크립트로는 처리할 수 없다.',
            live_total - mapped;
    end if;

    select count(*) into collisions from (
        select product_id from product_like
        union select product_id from recommendation_item
        union select product_id from product_event
    ) u where product_id not in (select old_id from id_map);
    if collisions > 0 then
        raise notice '카탈로그에 없는 유령 product_id %종 — 아래에서 지운다', collisions;
    end if;

    raise notice '가드 통과: 기존 %개 전부 매핑됨, 새 카탈로그 %개', mapped, stage_total;
end $$;

-- ---------------------------------------------------------------------------
-- 4. 죽은 참조 정리
-- ---------------------------------------------------------------------------
-- 🔴 반드시 새 카탈로그를 넣기 전에 지워야 한다.
--    구 카탈로그에 없던 product_id(77개 → 53개로 줄일 때 정리하지 않은 해외
--    브랜드 잔재)는 지금은 조회 실패라 무해하다. 그런데 신 카탈로그는 id가
--    1~102로 촘촘해서, 그대로 두면 그 id들이 전부 실재하는 상품을 가리키게
--    된다 — 죽어 있던 참조가 엉뚱한 상품으로 되살아난다.
--    예) Dr. Bronner's를 보고 남은 이벤트(id=1)가 Abib 조회 기록이 된다.

delete from product_like        where product_id not in (select old_id from id_map);
delete from recommendation_item where product_id not in (select old_id from id_map);
delete from product_event       where product_id not in (select old_id from id_map);

-- ---------------------------------------------------------------------------
-- 5. 사용자 데이터의 product_id 변환 (2단계)
-- ---------------------------------------------------------------------------
-- 구 id(3~76)와 신 id(1~102)의 범위가 겹쳐서 한 번에 UPDATE 하면 중간 상태에서
-- product_like 의 unique(user_id, product_id) 가 충돌한다. 임시 접두사로 한 번
-- 비켜놨다가 되돌린다. varchar(24)인 product_like 도 'TMP:' + 최대 3자라 안전하다.

update product_like        set product_id = 'TMP:' || product_id where product_id in (select old_id from id_map);
update recommendation_item set product_id = 'TMP:' || product_id where product_id in (select old_id from id_map);
update product_event       set product_id = 'TMP:' || product_id where product_id in (select old_id from id_map);

update product_like        t set product_id = m.new_id from id_map m where t.product_id = 'TMP:' || m.old_id;
update recommendation_item t set product_id = m.new_id from id_map m where t.product_id = 'TMP:' || m.old_id;
update product_event       t set product_id = m.new_id from id_map m where t.product_id = 'TMP:' || m.old_id;

do $$
declare leftover int;
begin
    select count(*) into leftover from (
        select product_id from product_like
        union all select product_id from recommendation_item
        union all select product_id from product_event
    ) u where product_id like 'TMP:%';
    if leftover > 0 then
        raise exception '임시 접두사가 남은 행 %건 — 변환이 덜 끝났다', leftover;
    end if;
end $$;

-- ---------------------------------------------------------------------------
-- 6. 카탈로그와 파생 테이블 교체
-- ---------------------------------------------------------------------------
-- 파생 테이블은 전부 새로 만든 데이터로 덮는다. 운영 스키마에는 외래키가 없어
-- 순서 제약이 없지만, 로컬(postgres-init)에는 ON DELETE CASCADE 외래키가 있어서
-- 자식부터 지우고 부모부터 넣는 순서를 지킨다 — 양쪽에서 같은 스크립트가 돌게.

delete from youtuber_reviews;
delete from product_reviews;
delete from product_inci_analysis;
delete from products_normalized;
delete from products_catalog;
delete from products_url;

insert into products_url (id, url, domain)
select id, url, domain from staging_url;
select setval(pg_get_serial_sequence('products_url', 'id'), (select max(id) from products_url));

insert into products_catalog (
    id, name, category, brand, thumbnail_url, mention_count, ad_ratio,
    content, products_url_id, asin, price
)
select id, name, category, brand, thumbnail_url, mention_count, ad_ratio,
       content, products_url_id, asin, price
  from staging_catalog;

insert into products_normalized select * from staging_normalized;
insert into product_inci_analysis select * from staging_inci;

insert into product_reviews (
    product_id, brand, product_name, category, positive_raw, negative_raw,
    functional_cosmetic_status, positive_tag, positive_tag_count,
    negative_tag, negative_tag_count
)
select product_id, brand, product_name, category, positive_raw, negative_raw,
       functional_cosmetic_status, positive_tag, positive_tag_count,
       negative_tag, negative_tag_count
  from staging_reviews;

insert into youtuber_reviews (id, product_id, youtuber_name, video_url, ad_likelihood, review)
select id, product_id, youtuber_name, video_url, ad_likelihood, review
  from staging_youtuber;

-- ---------------------------------------------------------------------------
-- 7. 사후 검증
-- ---------------------------------------------------------------------------
do $$
declare
    catalog_count int; orphan_like int; orphan_item int; orphan_event int;
    orphan_derived int;
begin
    select count(*) into catalog_count from products_catalog;
    if catalog_count <> (select count(*) from staging_catalog) then
        raise exception '카탈로그 적재 수 불일치 (%건)', catalog_count;
    end if;

    select count(*) into orphan_derived from (
        select product_id from products_normalized
        union all select product_id from product_inci_analysis
        union all select product_id from product_reviews
        union all select product_id from youtuber_reviews
    ) d where product_id not in (select id from products_catalog);
    if orphan_derived > 0 then
        raise exception '카탈로그에 없는 파생 데이터 %건', orphan_derived;
    end if;

    select count(*) into orphan_like  from product_like        where product_id not in (select id from products_catalog);
    select count(*) into orphan_item  from recommendation_item where product_id not in (select id from products_catalog);
    select count(*) into orphan_event from product_event       where product_id not in (select id from products_catalog);
    raise notice '카탈로그 %건. 카탈로그를 못 찾는 사용자 데이터 — 찜 %, 추천 %, 이벤트 % (변환 전부터 유령이던 행들)',
        catalog_count, orphan_like, orphan_item, orphan_event;
end $$;

-- Redis 변환에 쓸 표를 남긴다. 커밋 뒤 셸이 꺼내 간다.
drop table if exists catalog_id_migration;
create table catalog_id_migration as select old_id, new_id, asin from id_map;

COMMIT;
