-- identity 소유 테이블에 생성·수정 시각을 자동 기록하기 위한 컬럼(006 명세 FR-026).
--
-- 🔴 nullable 로 넣는다. 이 컬럼이 생기기 전에 만들어진 행이 이미 있으므로
--    not null 로 두면 기존 데이터가 든 저장소에서 스키마 변경이 실패한다(FR-027).
--    null = "이 컬럼 생기기 전에 만들어진 행".
--
-- ⚠️ users.created_at 은 이미 있고 not null 이다(V1). 그건 그대로 두고 updated_at 만 더한다.
-- ⚠️ user_consent.accepted_at 과 created_at 은 다른 개념이다 — 앞은 "동의한 시각"(도메인 사실),
--    뒤는 "이 행이 만들어진 시각"(기술적 사실). 합치지 않는다.
--
-- 멱등: 같은 DB 에 두 번 적용해도 안전하도록 IF NOT EXISTS 를 쓴다.

alter table users
    add column if not exists updated_at timestamp(6) with time zone;

alter table user_consent
    add column if not exists created_at timestamp(6) with time zone;

alter table user_consent
    add column if not exists updated_at timestamp(6) with time zone;
