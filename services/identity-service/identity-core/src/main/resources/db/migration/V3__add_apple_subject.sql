-- Apple 로그인 식별자(sub) — V1 api-server V13__add_apple_subject.sql 포팅.
--
-- ⚠️ 컬럼만 먼저 만든다. identity-auth 에는 아직 Apple 로그인 코드가 없다(UserJpaEntity 에 필드 없음).
--    ddl-auto=validate 는 "엔티티에 있는데 DB 에 없는 컬럼"만 잡으므로 DB 쪽이 앞서 있는 건 안전하다.
--
-- 유일 인덱스는 V4 에서 "활성 행에만" 거는 부분 인덱스로 만든다(V1 은 V13 에서 전체 UNIQUE 를 만들고
-- V14 에서 바로 교체했다 — 새 DB 에서 그 중간 상태를 재현할 이유가 없다).
--
-- 멱등(#26): add column if not exists.
alter table users add column if not exists apple_subject varchar(255);
