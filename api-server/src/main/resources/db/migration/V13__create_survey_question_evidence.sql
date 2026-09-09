-- ⚠️ 같은 내용이 세 곳에 있다. 저장소마다 마이그레이션 번호 계열이 달라 파일을 공유할 수 없다:
--      seoulection-server(V1) api-server  V15
--      seoulection-server-V2  api-server  V13   ← 이 파일. 로컬·운영에서 seoulection DB 의 주인
--      seoulection-server-V2  skin-service V10   (skin-db. 설문을 넘겨받을 자리)
--    한 곳만 고치면 어드민이 "relation ... does not exist" 로 500 을 낸다(2026-09-08 실측).
--
-- 설문 문항의 근거. "이걸 왜 묻는가"를 문항 옆에 붙여 둔다.
--
-- 왜 필요한가: 설문이 근거 기반이어야 한다는 요구가 붙었다. 지금은 문항과 선택지만 있어서
-- "이 문항을 왜 묻는지"가 사람 머릿속에만 있다. 문항을 고치거나 빼려 할 때 판단할 자료가 없고,
-- 사용자에게 "왜 묻는지" 설명할 근거도 없다.
--
-- 🔴 1:N 이다. 한 문항이 근거 하나만 가질 이유가 없다 — 논문 하나로 시작해도 나중에
--    가이드라인·임상자료가 붙는다. 1:1 로 만들면 두 번째 근거가 생기는 순간 스키마를 다시 바꾼다.
create table survey_question_evidence (
    id bigserial primary key,
    question_key varchar(32) not null references survey_question(question_key) on delete cascade,

    -- 이 근거가 무엇인지 한 줄. 목록에서 이것만 보고 고를 수 있어야 한다.
    title varchar(300) not null,

    -- 🔴 이 컬럼이 이 테이블의 목적이다. 링크만 모으면 "왜 묻는지"는 여전히 사람 머릿속에 남는다.
    --    링크를 열지 않고도 판단할 수 있게 요약을 강제한다.
    rationale text not null,

    -- 원문 링크. 내부 자료라 URL 이 없을 수 있어 nullable 이다.
    url varchar(1000),

    -- 근거의 종류. 신뢰도를 화면에서 구분해 보여 주기 위한 것이지 정렬 기준은 아니다.
    source_type varchar(30) not null default 'ARTICLE'
        check (source_type in ('PAPER', 'GUIDELINE', 'CLINICAL', 'ARTICLE', 'INTERNAL')),

    sort_order integer not null default 0,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

-- 문항 화면이 항상 "이 문항의 근거"를 순서대로 읽는다.
create index ix_survey_question_evidence_question
    on survey_question_evidence (question_key, sort_order);

-- 같은 링크를 같은 문항에 두 번 붙이는 것을 막는다.
-- ⚠️ url 이 null 인 내부 자료는 이 제약에 걸리지 않는다(Postgres 에서 null 은 서로 다르다) —
--    의도한 것이다. 링크 없는 근거는 제목이 같아도 다른 자료일 수 있다.
create unique index uq_survey_question_evidence_url
    on survey_question_evidence (question_key, url) where url is not null;
