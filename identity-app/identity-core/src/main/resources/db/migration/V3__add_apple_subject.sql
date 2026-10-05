-- 애플 로그인 계정 식별자 — api-server(V1 저장소) V13__add_apple_subject.sql 과 **같은 컬럼·같은 인덱스 이름**이다.
--
-- 멱등(#26): 운영 DB(api-server 와 공유, V1 이 이미 V13 을 적용)에 나중에 이 파일이 돌아도 터지지 않게
-- IF NOT EXISTS 로 쓴다. Postgres 는 ADD COLUMN·CREATE INDEX 에는 IF NOT EXISTS 가 있다(ADD CONSTRAINT 에는 없다).
--
-- 애플 계정은 이메일이 아니라 이 값으로 찾는다. null = 애플 계정이 아니다(유일 인덱스는 null 을 여럿 허용한다).
alter table users add column if not exists apple_subject varchar(255);
create unique index if not exists uk_users_apple_subject on users (apple_subject);
