-- 비동기 분석 요청을 리포트와 잇고, 모델 워커의 결과를 리포트에 보관한다.
--
-- 요청 시점에 동기 경로와 같은 분석(AILabTools → Mongo 원문 → skin_report)을 먼저 하고 그 리포트 id 를 요청 행에 적는다.
-- 모델 워커의 완료 이벤트(skin.analysis.completed.v1)가 오면 그 리포트의 model_* 컬럼을 채운다.
-- 모델 결과(얼굴 부위별 점수·지표·피부 나이)는 11지표와 구조가 달라 categories 에 섞지 않고 원형대로 둔다.

alter table skin_analysis_request
    -- 리포트가 지워지면(회원 탈퇴) 요청도 같이 지워진다. 요청만 있고 리포트가 없는 행(분석 실패 전 단계)은 null.
    add column report_id bigint references skin_report (id) on delete cascade;

create index idx_skin_analysis_request_report
    on skin_analysis_request (report_id);

alter table skin_report
    add column model_total_score   double precision,
    add column model_skin_age      double precision,
    add column model_region_scores jsonb,
    add column model_metrics       jsonb,
    add column model_version       varchar(100),
    add column model_completed_at  timestamp(6) with time zone;
