-- 기피·포함 성분 필터와 추천 후보 쿼리가 성분 이름을 lower(trim(coalesce(inci_name, raw_name))) 로 가공해 비교한다
-- (ProductCatalogJpaRepository.search·searchOrderByPrice*, AvoidIngredientRepositoryImpl, RecommendationCandidateController).
-- 기존 ix_product_ingredient_inci_name 은 inci_name 그대로라 이 식에 쓰이지 않아, 요청마다 product_ingredient 전체를 읽었다.
--
-- 근거(stage 부하테스트 LT-SQ-01, 2026-11-19, 상품 10배 = 1,720개·성분 61,470행, 기피 성분 필터 25 RPS 5분):
--   쿼리 평균 56.39ms → 2.12ms, API p95 84.7ms → 9.7ms. 같은 모양의 EXPLAIN 은 Seq Scan 52.6ms → Bitmap Index Scan 1.3ms.
--
-- 🔴 식은 쿼리와 글자 그대로 같은 모양이어야 플래너가 쓴다. 쿼리 쪽 식을 바꾸면 이 인덱스도 같이 바꿀 것.
-- product_id 를 뒤에 둔 이유: 식으로 찾은 행의 상품 id 로 바로 상품과 맞춰 본다(anti/semi join).
-- if not exists: stage 에는 같은 이름으로 손으로 먼저 만들어 두었다 — 그 DB 에서는 건너뛴다.
-- concurrently 를 쓰지 않는다: Flyway 트랜잭션 안에서는 쓸 수 없고, 운영 표가 수천 행이라 잠금이 순간이다.
create index if not exists ix_product_ingredient_normalized_name
    on product_ingredient ((lower(trim(coalesce(inci_name, raw_name)))), product_id);
