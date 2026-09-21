-- 기능성 판정 작업 큐와 큐 설정 — V1 api-server V25__functional_screening_jobs.sql +
-- V26__functional_screening_queue_settings.sql + V27__functional_screening_queue_defaults.sql 의 최종 스키마.
--
-- 주인은 product-db 다: admin-server 는 DB 를 갖지 않고 주인의 DB 에 소비자로 붙는다
-- (postgres-init/00-00-create-service-databases.sh 주석 참조).
--
-- ⚠️ product_id 는 PostgreSQL 카탈로그 ID 가 아니라 **Mongo 상품 ID** 다 → products_catalog FK 를 걸지 않는다.
create table if not exists functional_screening_jobs (
    product_id varchar(64) primary key,
    fingerprint varchar(64) not null,
    status varchar(16) not null check (status in ('QUEUED', 'RUNNING', 'COMPLETED', 'FAILED', 'CANCELLED')),
    message text,
    attempts integer not null default 0,
    queued_at timestamp with time zone not null default current_timestamp,
    started_at timestamp with time zone,
    finished_at timestamp with time zone,
    updated_at timestamp with time zone not null default current_timestamp
);

create index if not exists idx_functional_screening_jobs_queue
    on functional_screening_jobs(status, queued_at, product_id);

-- 설정은 단일 행(id = 1)이다. 기본값은 V1 V27 이 확정한 "10분마다 20건".
create table if not exists functional_screening_queue_settings (
    id integer primary key check (id = 1),
    auto_enqueue boolean not null default true,
    scan_interval_minutes integer not null default 10 check (scan_interval_minutes between 1 and 1440),
    capacity integer not null default 20 check (capacity between 1 and 1000),
    last_scan_at timestamp with time zone,
    updated_at timestamp with time zone not null default current_timestamp
);

insert into functional_screening_queue_settings(id) values (1)
on conflict (id) do nothing;
