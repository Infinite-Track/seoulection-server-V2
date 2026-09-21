-- 어드민 구매 링크 관리가 카탈로그 상품을 ASIN 으로 찾는다(Mongo 상품 ID 와 PostgreSQL 카탈로그 ID 는 독립) —
-- V1 api-server V24__ensure_products_catalog_asin.sql 포팅. asin 컬럼 자체는 V2 가 이미 만들었다.
alter table products_catalog add column if not exists asin varchar(20);

-- 일부러 non-unique 다: 이미 있는 중복 ASIN 이 배포를 막으면 안 된다.
-- 어드민은 모호한 매칭이면 임의 상품을 고치지 않고 거절한다.
create index if not exists idx_products_catalog_asin
    on products_catalog (asin);
