-- admin_status / published_at 을 되돌린다. V4 에서 추가했으나 중복이었다.
--
-- 왜: 어드민 워크플로 상태는 이미 MongoDB 의 ProductStatus 가 갖고 있다
--     (PENDING → NEED_MANUAL_REVIEW → INGREDIENTS_ADDED → ... → COMPLETE → SUMMARIZED).
--     stage()·workflowStep()·actionLabel() 까지 그 enum 이 결정한다.
--     V4 의 admin_status 는 같은 것을 더 거칠게 다시 만든 것이라, 두면 두 저장소가 어긋난다.
--
-- 공개 여부도 별도 컬럼이 필요 없다. 이 시스템에서 저장소가 곧 단계다:
--     MongoDB          파이프라인 작업 중. 어드민이 여기서 조회·검수한다.
--     products_catalog 사용자에게 보이는 것. 여기 올라온다 = 공개다.
--   → 그래서 published 플래그도, 사용자 조회의 상태 필터도 필요 없다.
--
-- ⚠️ name_ko 는 남긴다. 상태가 아니라 제품 데이터이고 어드민이 보완 입력한다.

alter table products_catalog drop column if exists admin_status;
alter table products_catalog drop column if exists published_at;
