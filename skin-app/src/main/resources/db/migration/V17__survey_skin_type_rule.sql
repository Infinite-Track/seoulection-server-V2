-- 설문 답으로 피부타입을 계산하는 규칙(통합본 V2.4 6장)을 어드민이 고칠 수 있게 데이터로 둔다(V1 V34 이식).
--
-- 한 행짜리 테이블(id = 1). 어느 문항이 T존·볼인지, 절단점 셋, 그리고 자기 선언(SKIN_TYPE_CHECK)과 계산값이
-- 다를 때 무엇을 우선할지. 리졸버가 호출마다 읽는다(캐시 없음) — 어드민 수정이 다음 추천부터 반영된다.
--
-- 규칙(점수 0~100, 높을수록 번들거림·건조감 적음):
--   T ≤ oily_max 이고 U ≤ oily_max           → oily
--   T ≤ oily_max 이고 U ≥ clear_min          → combination
--   T ≥ clear_min, U ≥ clear_min, 건조감 < dry_water_max → dry, 아니면 normal
--   그 밖의 조합·답 없음                       → 자기 선언으로 fallback
-- 절단점 50·75·40 은 파일럿 전 운영 초깃값이다(T ≤ 25 로 올릴지는 분포를 본 뒤).
-- FK 가 V16 의 _V24 문항을 가리키므로 V16 뒤에 돈다.

create table survey_skin_type_rule (
    id                    smallint primary key check (id = 1),
    t_zone_question_key   varchar(32) not null references survey_question (question_key),
    cheek_question_key    varchar(32) not null references survey_question (question_key),
    oily_max              integer not null check (oily_max between 0 and 100),
    clear_min             integer not null check (clear_min between 0 and 100),
    dry_water_max         integer not null check (dry_water_max between 0 and 100),
    -- true 면 자기 선언이 있을 때 그것을 쓰고 계산값은 자기 선언이 없을 때만 쓴다.
    prefer_self_declared  boolean not null default false,
    updated_at            timestamp(6) with time zone not null default now(),
    check (oily_max < clear_min)
);

insert into survey_skin_type_rule (id, t_zone_question_key, cheek_question_key, oily_max, clear_min, dry_water_max, prefer_self_declared)
values (1, 'OILY_INTENSITY_CORE_V24', 'OILY_INTENSITY_SITUATIONAL_V24', 50, 75, 40, false);
