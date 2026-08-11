-- 상품 가격. 카탈로그 CSV(product_catalog.csv)에는 처음부터 있었지만 엔티티가 매핑하지 않아
-- 스키마에 없던 컬럼이다 — 목록 가격 정렬(GET /products?sort=price_asc|price_desc)을 붙이면서 매핑했다.
--
-- ⚠️ if not exists 를 쓰는 이유는 V1__baseline.sql 머리말과 같다: 로컬·compose 에서는
--    postgres-init/00-create-and-reset-product-tables.sh 가 Flyway보다 먼저 같은 ALTER 를 돌린다.
--    Flyway만 도는 환경(운영·CI)에서는 여기서 처음 생긴다. 없으면 ddl-auto=validate 가 기동을 막는다.
alter table products_catalog add column if not exists price numeric(10, 2);
