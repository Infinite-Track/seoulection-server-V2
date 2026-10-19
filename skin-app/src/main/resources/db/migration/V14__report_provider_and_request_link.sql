-- 리포트에 "누가 만들었나" 꼬리표를 달고, 비동기 분석 요청을 리포트와 잇는다. 표시용 중복 컬럼은 지운다.
--
-- 배경: 사진 분석기가 AILabTools 에서 자체 모델로 바뀐다. 두 분석기는 주는 지표가 달라서
-- (AILabTools 10지표, 모델은 모공·주름·색소 3지표 + 피부 나이) 공급자별 컬럼을 두면 전환 뒤 한쪽이 전부 null 이 된다.
-- 그래서 skin_report 는 "사진으로 잰 표준 지표(categories)" 만 들고, 공급자 고유 값은 Mongo 원문(skin_analysis_raw)에만 둔다.
-- 어느 분석기의 결과인지는 provider·model_version 두 컬럼으로 구분한다.

alter table skin_report
    add column provider      varchar(32),
    add column model_version varchar(100);

-- 기존 행은 전부 동기 경로였다. 원문이 있으면 AILabTools, 없으면 로컬 Mock 이다.
update skin_report set provider = case when raw_id is null then 'mock' else 'ailabtools' end;

alter table skin_report alter column provider set not null;

-- skin_type(표시용 이름)은 skin_type_code 에서 enum 으로 만들 수 있어 저장하지 않는다.
-- top_concerns 는 사진 값만으로 저장 시점에 뽑던 것인데, 이제 설문과 합친 최종 지표에서 조회 때 뽑는다.
alter table skin_report
    drop column skin_type,
    drop column top_concerns;

-- 피부 타입은 모델이 주지 않는다 — 설문 SKIN_TYPE_CHECK 에서 채우고, "모름"이거나 답이 없으면 비운다.
alter table skin_report alter column skin_type_code drop not null;

-- categories 항목의 label(영문 표기)은 SkinCategory enum 이 응답을 만들 때 붙인다. 저장된 값에서 걷어낸다.
update skin_report
set categories = coalesce(
        (select jsonb_agg(item - 'label' order by ordinality)
         from jsonb_array_elements(categories) with ordinality as t(item, ordinality)),
        '[]'::jsonb);

-- 비동기 요청: 요청 시점에는 리포트가 없다(모델 완료 이벤트가 만든다). 완료 뒤 report_id 가 채워진다.
alter table skin_analysis_request
    -- 리포트가 지워지면(회원 탈퇴) 요청도 같이 지워진다. 아직 완료 전이거나 실패한 요청은 null.
    add column report_id       bigint references skin_report (id) on delete cascade,
    -- 프론트가 촬영 시점에 보낸 선명도. 리포트가 완료 때 만들어지므로 그때까지 요청 행이 들고 있는다.
    add column photo_sharpness double precision,
    -- 모델 워커의 실패 코드(NO_FACE·LOW_QUALITY·MODEL_ERROR). 성공·대기 중이면 null.
    add column failure_reason  varchar(32),
    -- 요청에 들어간 사진 방향(["front"] 또는 ["front","left","right"]). 완료 때 모델 원문 옆에 옮겨 적는다.
    add column poses           jsonb;

create index idx_skin_analysis_request_report
    on skin_analysis_request (report_id);
