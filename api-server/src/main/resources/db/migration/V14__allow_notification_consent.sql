-- 알림 수신 동의(NOTIFICATION_RECEIVE)를 user_consent 에 저장할 수 있게 한다(006 T098, 명세 FR-022a·A-15).
--
-- 🔴 user_consent 스키마의 주인은 api-server 다(identity 는 main 에서 Flyway off — likely-mistakes #16c).
--    identity 코드의 ConsentType 에 값을 추가해도 이 제약을 안 바꾸면 **DB 가 insert 를 거부**한다.
--    identity 의 테스트용 마이그레이션(V2__allow_notification_consent.sql)도 같은 목록으로 맞춘다.
--
-- 멱등(#26): Postgres 는 ADD CONSTRAINT IF NOT EXISTS 가 없다 → DROP IF EXISTS 후 ADD.
--    같은 DB 에 두 번 적용해도 결과가 같다.
--
-- ⚠️ user_consent_consent_type_check: 예전에 ddl-auto=update 로 떠 있던 DB 에는 Hibernate 가
--    @Enumerated(STRING) 에서 자동 생성한 CHECK 가 이 이름으로 남아 있을 수 있다(#16c·#24).
--    남아 있으면 새 값이 그쪽에 걸리므로 함께 지운다. 없으면 아무 일도 없다.

alter table user_consent drop constraint if exists user_consent_consent_type_check;
alter table user_consent drop constraint if exists ck_user_consent_type;

alter table user_consent add constraint ck_user_consent_type check (consent_type in (
    'AGE_OVER_14',
    'TERMS_OF_SERVICE',
    'PRIVACY_COLLECTION_USE',
    'SENSITIVE_INFORMATION_PROCESSING',
    'AI_ANALYSIS_DISCLAIMER',
    'NOTIFICATION_RECEIVE'
));
