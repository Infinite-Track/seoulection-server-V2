-- 모공 문항은 사진 없는 설문 전용 경로로 옮기고 민감도 직접·상황형을 CORE로 구성한다.

-- 회원·비회원 모두 임의 응답이 아닌 필수 선택 정책을 사용한다.
update survey_option set active = false where code = 'NOT_SURE';
update survey_option set active = false
where question_key = 'OILY_INTENSITY_SITUATIONAL' and code = 'OILY_SIT_NOT_APPLICABLE';

insert into survey_question (question_key, title, sort_order, active, tier)
values
    ('SENSITIVITY_DIRECT', 'How would you describe your skin''s overall sensitivity?', 5, true, 'CORE'),
    ('SENSITIVITY_SITUATIONAL',
     'When your skin encounters a change — such as a new skincare product, different weather, or stronger cleansing — how does it usually react?',
     9, true, 'CORE'),
    ('PORES_DIRECT', 'How visible are your pores?', 11, true, 'PHOTO_SUBSTITUTE')
on conflict (question_key) do update
set title = excluded.title, sort_order = excluded.sort_order, active = true, tier = excluded.tier;

update survey_option set active = false where question_key = 'SENSITIVITY_DIRECT';
update survey_option set active = true
where question_key = 'PORES_DIRECT' and code <> 'NOT_SURE';

insert into survey_option (question_key, code, label, value, sort_order, exclusive, active)
values
    ('SENSITIVITY_DIRECT', 'SENSITIVITY_VERY_SENSITIVE',
     'Very sensitive — it frequently becomes red, itchy, or irritated', 0, 1, true, true),
    ('SENSITIVITY_DIRECT', 'SENSITIVITY_SENSITIVE',
     'Sensitive — it reacts fairly easily to products or environmental changes', 33, 2, true, true),
    ('SENSITIVITY_DIRECT', 'SENSITIVITY_SLIGHTLY_SENSITIVE',
     'Slightly sensitive — it reacts occasionally, but usually remains comfortable', 66, 3, true, true),
    ('SENSITIVITY_DIRECT', 'SENSITIVITY_NOT_VERY_SENSITIVE',
     'Not very sensitive — it rarely reacts to products or environmental changes', 100, 4, true, true),
    ('SENSITIVITY_SITUATIONAL', 'SENSITIVITY_SIT_STRONG_LONG',
     'Strong redness, itching, burning, or irritation that lasts for hours or longer', 0, 1, true, true),
    ('SENSITIVITY_SITUATIONAL', 'SENSITIVITY_SIT_NOTICEABLE_SETTLES',
     'Noticeable discomfort or redness that settles after some time', 33, 2, true, true),
    ('SENSITIVITY_SITUATIONAL', 'SENSITIVITY_SIT_MILD_BRIEF',
     'Mild discomfort for a short time that recovers quickly', 66, 3, true, true),
    ('SENSITIVITY_SITUATIONAL', 'SENSITIVITY_SIT_NO_REACTION',
     'Usually remains comfortable without a noticeable reaction', 100, 4, true, true)
on conflict (question_key, code) do update
set label = excluded.label, value = excluded.value, sort_order = excluded.sort_order,
    exclusive = excluded.exclusive, active = true;

update survey_question
set sort_order = case question_key
    when 'AVOIDANCE' then 1 when 'WATER_DIRECT' then 2 when 'ROUGH_DIRECT' then 3
    when 'OILY_INTENSITY_DIRECT' then 4 when 'SENSITIVITY_DIRECT' then 5
    when 'WATER_SITUATIONAL' then 6 when 'ROUGH_SITUATIONAL' then 7
    when 'OILY_INTENSITY_SITUATIONAL' then 8 when 'SENSITIVITY_SITUATIONAL' then 9
    when 'SKIN_TYPE_CHECK' then 10 when 'PORES_DIRECT' then 11
    when 'BLACKHEAD_DIRECT' then 12 when 'MELANIN_DIRECT' then 13
    when 'ACNE_DIRECT' then 14 when 'RED_SPOT_DIRECT' then 15
    when 'WRINKLE_DIRECT' then 16
    else sort_order end
where active = true;

update survey_question
set title = 'After your usual morning skincare routine — including sunscreen or makeup, if you use them — how soon does your skin start looking shiny or greasy?'
where question_key = 'OILY_INTENSITY_SITUATIONAL';

update survey_option
set label = 'It rarely gets shiny — my skin tends to stay matte or feel dry instead'
where question_key = 'OILY_INTENSITY_SITUATIONAL' and code = 'OILY_SIT_RARELY_DRY';
