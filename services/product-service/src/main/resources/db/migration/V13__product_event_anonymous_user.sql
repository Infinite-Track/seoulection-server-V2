-- 행동 로그를 익명 집계로 남길 수 있게 한다 — V1 api-server V14__anonymize_withdrawn_users.sql 의 product_event 부분.
--
-- 회원이 탈퇴하면 user_id 를 NULL 로 끊는다: 개인과의 연결은 사라지고 집계(어떤 상품이 얼마나 눌렸나)는 남는다.
--
-- ⚠️ V1 은 같은 마이그레이션에서 이미 탈퇴한 사용자의 product_event·product_like 를 백필로 정리했다.
--    V2 는 users 가 identity-db 에 있어 여기서는 누가 탈퇴했는지 알 수 없다 — 정리는 탈퇴 이벤트/내부 API 를
--    받는 앱 코드가 해야 한다(미구현). 이 마이그레이션은 그 코드가 설 자리만 만든다.
alter table product_event alter column user_id drop not null;
