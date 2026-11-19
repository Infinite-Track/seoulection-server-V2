-- 상품 목록의 기피 성분 필터가 상품마다 "기피 성분이 하나라도 있나"를 묻는다(ProductCatalogSearchSql 의 left join lateral … limit 1).
-- 그 확인은 product_id = ? and 가공 이름 in (…) 모양이라, product_id 가 앞에 오는 인덱스가 있어야 상품 하나에 한 번만 찾아간다.
-- V22 의 (가공 이름, product_id) 는 자동완성·그룹 개수처럼 이름으로 먼저 찾는 쿼리에 쓰인다 — 둘 다 둔다.
--
-- 근거(stage 부하테스트 LT-CHAIN-01, 2026-11-19, 상품 8,600개·성분 30.7만 행, 기피 성분 46개):
--   일반 계획(generic plan) 첫 페이지 2,292블록·5.2ms → 156블록·1.7ms.
--
-- 🔴 식은 쿼리(ProductCatalogSearchSql.NORMALIZED_NAME)와 글자 그대로 같아야 한다.
-- if not exists: stage 에는 같은 이름으로 손으로 먼저 만들어 두었다.
create index if not exists ix_product_ingredient_product_normalized_name
    on product_ingredient (product_id, (lower(trim(coalesce(inci_name, raw_name)))));
