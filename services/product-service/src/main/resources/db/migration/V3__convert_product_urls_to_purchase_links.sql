-- 상품별 판매 링크를 1:1 참조에서 1:N 소유 관계로 전환한다.
-- 기존 products_catalog.products_url_id 데이터는 product_id로 안전하게 이관한다.

alter table products_url add column if not exists product_id varchar(64);
alter table products_url add column if not exists region varchar(8) not null default 'US';
alter table products_url add column if not exists active boolean not null default true;
alter table products_url add column if not exists verified_at timestamp(6) with time zone;
alter table products_url add column if not exists created_at timestamp(6) with time zone not null default current_timestamp;
alter table products_url add column if not exists updated_at timestamp(6) with time zone not null default current_timestamp;

update products_url link
set product_id = catalog.id
from products_catalog catalog
where catalog.products_url_id = link.id
  and link.product_id is null;

-- 어떤 카탈로그에도 연결되지 않았던 URL은 상품 상세에서 쓸 수 없는 고아 데이터다.
delete from products_url where product_id is null;

alter table products_url alter column product_id set not null;
alter table products_url drop column if exists products_url_id;

create index if not exists idx_products_url_product_active
    on products_url (product_id, active, created_at desc);

alter table products_catalog drop column if exists products_url_id;
