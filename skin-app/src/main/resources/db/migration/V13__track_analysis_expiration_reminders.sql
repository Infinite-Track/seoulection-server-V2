alter table skin_report
    add column expired_reminder_sequence integer not null default 0,
    add column expired_last_sent_at timestamp(6) with time zone;

create index idx_skin_report_expiration_scan
    on skin_report (analyzed_at, expired_last_sent_at);
