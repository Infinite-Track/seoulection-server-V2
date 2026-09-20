-- 알림 수신 동의(NOTIFICATION_RECEIVE) 허용 — api-server V14__allow_notification_consent.sql 과 **같은 내용**이다.
--
-- ⚠️ 지금은 테스트에서만 적용된다(main 은 spring.flyway.enabled=false, 스키마 주인은 api-server — #16c).
--    V1 헤더의 원칙대로 api-server 의 user_consent DDL 과 손으로 맞춘다. 어긋나면 쿼리 시점에 터진다.
--
-- 멱등(#26): Postgres 는 ADD CONSTRAINT IF NOT EXISTS 가 없다 → DROP IF EXISTS 후 ADD.
-- user_consent_consent_type_check 는 Hibernate 가 자동 생성했을 수 있는 옛 CHECK 이름이다(#24). 없으면 무시된다.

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
