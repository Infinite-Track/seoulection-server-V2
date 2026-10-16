create table skin_analysis_request (
    request_id varchar(64) primary key,
    user_id bigint not null,
    status varchar(16) not null,
    result_payload text,
    created_at timestamp(6) with time zone not null,
    completed_at timestamp(6) with time zone,
    constraint ck_skin_analysis_request_status
        check (status in ('PENDING', 'SUCCEEDED', 'FAILED'))
);

create index idx_skin_analysis_request_user_created
    on skin_analysis_request (user_id, created_at desc);
