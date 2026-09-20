-- 상품 상세가 정규화 테이블(product_ingredient · product_efficacies · product_ingredient_efficacy)만 읽게 되어
-- 옛 저장소를 없앤다 — V1 api-server V22__create_product_ingredient_efficacy.sql 의 마지막 줄.
-- V17 에서 "product-catalog 가 아직 읽는다"는 이유로 미뤄 둔 것이다.
--
-- 같이 사라지는 것: 상품 단위 요약값 overall_safety_score · inci_coverage. V1 과 같이 응답에서도 뺐다.
-- 멱등(#26): if exists.
drop table if exists product_inci_analysis;
