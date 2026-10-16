-- 회원 탈퇴 등 다른 서비스에 알릴 이벤트의 outbox(transactional outbox).
--
-- 업무 변경(users soft-delete)과 같은 트랜잭션에서 한 줄을 넣고, 릴레이(OutboxRelayService)가 커밋 뒤 Kafka 로 보낸다.
-- 그래서 "탈퇴는 커밋됐는데 이벤트는 유실" / "탈퇴는 롤백됐는데 이벤트는 발행" 둘 다 생기지 않는다.
--
-- payload 는 jsonb 가 아니라 text 다 — jsonb 는 키 순서·공백을 바꿔 저장한다. 보낸 바이트가 기록과 같아야 추적이 쉽다.
-- 멱등(#26): 운영 DB 에 나중에 돌아도 터지지 않게 IF NOT EXISTS.
create table if not exists outbox_message (
    id           bigserial    primary key,
    event_id     uuid         not null unique,
    event_type   varchar(100) not null,
    topic        varchar(249) not null,
    message_key  varchar(255) not null,
    payload      text         not null,
    occurred_at  timestamptz  not null,
    published_at timestamptz,
    attempts     integer      not null default 0,
    last_error   varchar(1000)
);

-- 릴레이는 미발행 행만 오래된 순으로 읽는다. 발행된 행이 쌓여도 이 인덱스는 커지지 않는다.
create index if not exists idx_outbox_message_pending on outbox_message (id) where published_at is null;
