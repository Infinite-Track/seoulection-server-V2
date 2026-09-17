-- 구매 링크 노출 순서(상품당 최대 3개) — V1 api-server V23__purchase_link_display_order.sql 포팅.
--
-- ⚠️ product-service 코드는 아직 display_order 를 쓰지 않는다 — 이 마이그레이션 이후 코드가 포팅되기 전까지
--    새로 만든 링크는 display_order 가 NULL 이다. 코드 포팅 때 NULL 행을 다시 채워야 한다.
alter table products_url add column if not exists display_order integer;

with ranked as (
    select id,
           row_number() over (partition by product_id order by created_at asc, id asc) as position
    from products_url
    where active = true
)
update products_url link
set display_order = ranked.position
from ranked
where link.id = ranked.id;

update products_url
set active = false, display_order = null, updated_at = current_timestamp
where active = true and display_order > 3;

create index if not exists idx_products_url_product_display
    on products_url(product_id, active, display_order);

-- V1 V16 은 링크 → 카탈로그 FK 를 걸었는데 V2 V3 에는 빠져 있었다. 상품이 지워지면 링크도 같이 지워진다.
-- 카탈로그에 없는 상품을 가리키는 링크는 어떤 화면에서도 조회되지 않는 고아 데이터다(V3 의 고아 정리와 같은 기준) —
-- 남겨 두면 FK 추가가 실패해 기동이 막힌다.
-- 멱등(#26): Postgres 는 ADD CONSTRAINT IF NOT EXISTS 가 없다 → DROP IF EXISTS 후 ADD.
delete from products_url link
where not exists (select 1 from products_catalog catalog where catalog.id = link.product_id);

alter table products_url drop constraint if exists products_url_product_id_fkey;
alter table products_url add constraint products_url_product_id_fkey
    foreign key (product_id) references products_catalog(id) on delete cascade;
