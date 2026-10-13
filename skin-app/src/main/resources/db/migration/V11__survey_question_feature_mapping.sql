-- 설문 문항 → 피부 지표 매핑을 코드에서 데이터로 옮긴다.
--
-- 지금까지는 SurveyFeatureResolver 의 고정 목록(FEATURE_QUESTIONS)이 "어떤 문항이 어느 지표에 들어가는가"를
-- 정했다. 그래서 관리자가 어드민에서 새 문항을 만들어도 추천 계산에는 조용히 빠졌다(오류 없음).
-- 이제 문항 행이 자기 지표(feature_key)·비중(weight)·역할(role)을 들고, 리졸버는 그걸 읽어 가중 평균을 낸다.
--
-- feature_key 는 skin_score_policy(feature_key) 를 참조한다 — 그 테이블이 지표 10개의 마스터다.
-- 'water' / 'Water' / 'hydration' 같은 오타는 FK 위반으로 거부된다. 지표 추가는 추천 서버의
-- PRODUCT_FEATURES 와 제품 데이터가 함께 바뀌어야 하므로 여전히 코드 작업이다.

alter table survey_question
    add column feature_key varchar(64) references skin_score_policy (feature_key),
    -- 같은 지표에 묶인 문항들 사이의 비중(%). 합이 100이 아니어도 리졸버가 "답한 문항의 비중 합"으로 나눈다.
    add column weight integer not null default 100 check (weight between 0 and 100),
    -- SCORE: 지표 점수 산식에 들어간다(tier 의 CORE 와 다른 축이라 이름을 다르게 둔다). MODIFIER: 보조값으로만 저장(산식 밖). FLAG: 표시·규칙용(점수 없음).
    add column role varchar(16) not null default 'SCORE' check (role in ('SCORE', 'MODIFIER', 'FLAG'));

alter table survey_option
    -- 이 선택지를 고르면 문항의 지표 점수에 상한을 건다(0~100). 예: 결절 "예" → acne_score 는 최대 25.
    add column caps_feature_at integer check (caps_feature_at between 0 and 100),
    -- 이 선택지를 고르면 결과 화면에 피부과 진료 안내를 띄운다.
    add column refer_dermatologist boolean not null default false;

alter table skin_score_policy
    -- 답한 SCORE 문항의 비중 합이 전체 SCORE 비중의 이 비율 미만이면 그 지표는 계산하지 않는다(null).
    -- 예: 민감 5문항(각 20%)에서 0.8 → 4문항 이상 답해야 점수가 나온다.
    add column min_answered_weight float(53) not null default 0.5
        check (min_answered_weight between 0 and 1);

-- 지금 코드에 박힌 매핑을 그대로 옮긴다 → 배포 직후 계산 결과는 이전과 같다.
-- 두 문항짜리 지표는 50/50(= 기존 단순 평균), 한 문항짜리는 100.
update survey_question set feature_key = 'water_score',          weight = 50 where question_key in ('WATER_DIRECT', 'WATER_SITUATIONAL');
update survey_question set feature_key = 'rough_score',          weight = 50 where question_key in ('ROUGH_DIRECT', 'ROUGH_SITUATIONAL');
update survey_question set feature_key = 'oily_intensity_score', weight = 50 where question_key in ('OILY_INTENSITY_DIRECT', 'OILY_INTENSITY_SITUATIONAL');
update survey_question set feature_key = 'sensitivity_score',    weight = 50 where question_key in ('SENSITIVITY_DIRECT', 'SENSITIVITY_SITUATIONAL');
update survey_question set feature_key = 'pores_score',          weight = 100 where question_key = 'PORES_DIRECT';
update survey_question set feature_key = 'blackhead_score',      weight = 100 where question_key = 'BLACKHEAD_DIRECT';
update survey_question set feature_key = 'melanin_score',        weight = 100 where question_key = 'MELANIN_DIRECT';
update survey_question set feature_key = 'acne_score',           weight = 100 where question_key = 'ACNE_DIRECT';
update survey_question set feature_key = 'red_spot_score',       weight = 100 where question_key = 'RED_SPOT_DIRECT';
update survey_question set feature_key = 'wrinkle_score',        weight = 100 where question_key = 'WRINKLE_DIRECT';
-- AVOIDANCE, AVOID_INGREDIENT, SKIN_TYPE_CHECK 는 점수가 아니라 feature_key 를 비워 둔다(FLAG 로 표시).
update survey_question set role = 'FLAG' where question_key in ('AVOIDANCE', 'AVOID_INGREDIENT', 'SKIN_TYPE_CHECK');

-- 기존 "두 문항 중 하나만 답해도 계산" 동작을 유지한다(50/100 = 0.5 ≥ 0.5).
-- 문항을 늘리는 지표(예: 민감 5문항)는 그때 이 값을 함께 올린다.
update skin_score_policy set min_answered_weight = 0.5;

create index if not exists ix_survey_question_feature on survey_question (feature_key) where feature_key is not null;
