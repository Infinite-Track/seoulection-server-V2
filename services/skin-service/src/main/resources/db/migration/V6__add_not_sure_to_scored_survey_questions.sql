-- 모든 점수형 설문에 결측 선택지를 추가한다. value=null이라 피부 점수 평균에서는 제외된다.
insert into survey_option (question_key, code, label, value, sort_order, exclusive, active)
select question_key, 'NOT_SURE', 'Not sure', null, 99, true, true
from survey_question
where question_key in (
    'WATER_DIRECT', 'ROUGH_DIRECT', 'PORES_DIRECT', 'OILY_INTENSITY_DIRECT',
    'WATER_SITUATIONAL', 'ROUGH_SITUATIONAL', 'OILY_INTENSITY_SITUATIONAL',
    'BLACKHEAD_DIRECT', 'MELANIN_DIRECT', 'ACNE_DIRECT', 'RED_SPOT_DIRECT',
    'SENSITIVITY_DIRECT', 'WRINKLE_DIRECT'
)
on conflict (question_key, code) do update
set label = excluded.label,
    value = excluded.value,
    sort_order = excluded.sort_order,
    exclusive = excluded.exclusive,
    active = excluded.active;
