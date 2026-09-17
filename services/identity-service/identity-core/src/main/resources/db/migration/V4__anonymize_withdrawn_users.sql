-- 회원 탈퇴 시 개인정보를 지우고, 탈퇴자와 활성 사용자를 확실히 갈라놓는다 —
-- V1 api-server V14__anonymize_withdrawn_users.sql 중 **identity 가 소유한 테이블(users·user_consent)** 부분.
--
-- 왜: soft-delete 행이 email 의 UNIQUE 를 계속 점유해서, 탈퇴한 사람이 같은 계정으로 재가입할 수 없다
--     (조회는 @SQLRestriction 이 가려 "없음"으로 보이는데 INSERT 는 DB 제약에 걸린다).
--
-- 🔴 V1 은 한 DB 라서 같은 마이그레이션이 product_like·product_event·survey_answer·skin_report·
--    recommendation_item 까지 정리했다. V2 는 DB 가 서비스별로 갈려 있어 여기서는 **할 수 없다** —
--    다른 서비스의 개인 데이터 정리는 탈퇴 이벤트/내부 API 로 각 주인이 해야 한다(미구현, 앱 코드 포팅 대상).
--    product-db 쪽 스키마 준비(product_event.user_id nullable)는 product-service V13 이 한다.

-- ── 0. 가입 경로 컬럼 ─────────────────────────────────────────────────────
-- 익명화하면 apple_subject 가 지워진다 → 그 값 없이는 "Apple 로 가입했다가 탈퇴한 사람"을 셀 수 없다.
-- 🔴 백필은 반드시 아래 익명화(2번)보다 먼저 와야 한다 — 익명화가 apple_subject 를 지운다.
-- ⚠️ nullable 로 둔다. 지금 identity 코드는 이 값을 쓰지 않는다 — NOT NULL 이면 가입 INSERT 가 전부 실패한다.
alter table users add column if not exists signup_provider varchar(20);

update users
   set signup_provider = case when apple_subject is not null then 'apple' else 'google' end
 where signup_provider is null;

-- ── 1. 이미 탈퇴한 행들의 동의 이력 삭제(백필) ─────────────────────────────
delete from user_consent where user_id in (select id from users where deleted_at is not null);

-- ── 2. 이미 탈퇴한 행들의 개인정보 익명화 ─────────────────────────────────
-- .invalid 는 RFC 2606 예약 TLD 라 실존할 수 없다 → 실수로 메일이 나가도 도달하지 않는다.
update users
   set email            = 'withdrawn-' || id || '@deleted.invalid',
       nickname         = 'Withdrawn member',
       password         = md5(random()::text || clock_timestamp()::text),
       birth_year       = null,
       age_confirmed_at = null,
       apple_subject    = null
 where deleted_at is not null
   and email not like '%@deleted.invalid';

-- ── 3. UNIQUE 를 "활성 행에만" 건다 ───────────────────────────────────────
-- 앱의 @SQLRestriction("deleted_at IS NULL") 과 조건을 일치시킨다.
-- ⚠️ email 의 UNIQUE 는 baseline 에서 컬럼 인라인으로 만들어져 이름이 환경에 따라 다를 수 있다.
--    이름을 가정하지 않고 찾아서 지운다.
do $$
declare c record;
begin
    for c in select conname from pg_constraint
              where conrelid = 'users'::regclass and contype = 'u'
    loop
        execute format('alter table users drop constraint %I', c.conname);
    end loop;
end $$;

drop index if exists uk_users_apple_subject;

create unique index if not exists uk_users_email_active
    on users (email) where deleted_at is null;
create unique index if not exists uk_users_apple_subject_active
    on users (apple_subject) where deleted_at is null;
