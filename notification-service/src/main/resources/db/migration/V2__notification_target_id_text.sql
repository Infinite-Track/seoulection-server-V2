-- 알림의 이동 대상 식별자를 문자열로 바꾼다.
--
-- 왜: 상품 식별자(products_catalog.id)가 varchar(64) 다. 신규 상품 피드(product 내부 API)도
--     productId 를 **문자열**로 준다(contracts/notification-feeds.md). bigint 로 두면 숫자가 아닌 id 를 담지 못한다.
--
-- ⚠️ 기존 행은 bigint → 문자열로 그대로 옮겨진다(1 → '1'). 값이 줄어드는 방향이 아니라 손실이 없다.
-- 멱등: 이미 varchar(64) 인 컬럼에 다시 적용해도 같은 타입으로의 변환이라 오류가 없다(#26).
alter table notification
    alter column target_id type varchar(64) using target_id::varchar;
