-- 유분 설문을 직접형·상황형 두 문항으로 나누고, 모공 상황형 문항을 노출에서 제외한다.
-- SurveyMasterDataSeeder는 ON CONFLICT DO NOTHING이므로 기존 DB는 이 마이그레이션으로 갱신한다.

update survey_question
set active = false
where question_key = 'PORES_SITUATIONAL';

update survey_option
set active = false
where question_key = 'PORES_SITUATIONAL';

insert into survey_question (question_key, title, sort_order, active, tier)
values
    ('OILY_INTENSITY_DIRECT',
     'How would you describe your skin''s oil level?',
     5, true, 'CORE'),
    ('OILY_INTENSITY_SITUATIONAL',
     'After applying makeup or sunscreen in the morning, how soon does your skin start looking shiny or greasy?',
     8, true, 'CORE')
on conflict (question_key) do update
set title = excluded.title,
    sort_order = excluded.sort_order,
    active = excluded.active,
    tier = excluded.tier;

-- 기존 OILY_INTENSITY_DIRECT 선택지는 상황형 의미였으므로 더 이상 신규 응답에 노출하지 않는다.
update survey_option
set active = false
where question_key = 'OILY_INTENSITY_DIRECT';

insert into survey_option (question_key, code, label, value, sort_order, exclusive, active)
values
    ('OILY_INTENSITY_DIRECT', 'OILY_VERY_OILY',
     'Very oily — shiny all over the day', 0, 1, true, true),
    ('OILY_INTENSITY_DIRECT', 'OILY_T_ZONE',
     'Oily mainly in the T-zone', 33, 2, true, true),
    ('OILY_INTENSITY_DIRECT', 'OILY_SLIGHTLY_BALANCED',
     'Slightly oily, mostly balanced', 66, 3, true, true),
    ('OILY_INTENSITY_DIRECT', 'OILY_LITTLE_TO_NONE',
     'Little to no oil — often feels matte or dry', 100, 4, true, true),
    ('OILY_INTENSITY_SITUATIONAL', 'OILY_SIT_WITHIN_1_2H',
     'Within 1–2 hours', 0, 1, true, true),
    ('OILY_INTENSITY_SITUATIONAL', 'OILY_SIT_MIDDAY',
     'Around midday', 33, 2, true, true),
    ('OILY_INTENSITY_SITUATIONAL', 'OILY_SIT_END_OF_DAY',
     'Only by the end of the day', 66, 3, true, true),
    ('OILY_INTENSITY_SITUATIONAL', 'OILY_SIT_RARELY_DRY',
     'It rarely gets shiny — makeup tends to cling or look dry instead', 100, 4, true, true),
    ('OILY_INTENSITY_SITUATIONAL', 'OILY_SIT_NOT_APPLICABLE',
     'I don''t wear makeup or sunscreen', null, 5, true, true)
on conflict (question_key, code) do update
set label = excluded.label,
    value = excluded.value,
    sort_order = excluded.sort_order,
    exclusive = excluded.exclusive,
    active = excluded.active;

-- 화면 노출 순서: 직접형 묶음 뒤에 상황형 묶음이 이어지도록 정렬한다.
update survey_question
set sort_order = case question_key
    when 'AVOIDANCE' then 1
    when 'WATER_DIRECT' then 2
    when 'ROUGH_DIRECT' then 3
    when 'PORES_DIRECT' then 4
    when 'OILY_INTENSITY_DIRECT' then 5
    when 'WATER_SITUATIONAL' then 6
    when 'ROUGH_SITUATIONAL' then 7
    when 'OILY_INTENSITY_SITUATIONAL' then 8
    when 'SKIN_TYPE_CHECK' then 9
    when 'BLACKHEAD_DIRECT' then 10
    when 'MELANIN_DIRECT' then 11
    when 'ACNE_DIRECT' then 12
    when 'RED_SPOT_DIRECT' then 13
    when 'SENSITIVITY_DIRECT' then 14
    when 'WRINKLE_DIRECT' then 15
    else sort_order
end
where question_key in (
    'AVOIDANCE', 'WATER_DIRECT', 'ROUGH_DIRECT', 'PORES_DIRECT',
    'OILY_INTENSITY_DIRECT', 'WATER_SITUATIONAL', 'ROUGH_SITUATIONAL',
    'OILY_INTENSITY_SITUATIONAL', 'SKIN_TYPE_CHECK', 'BLACKHEAD_DIRECT',
    'MELANIN_DIRECT', 'ACNE_DIRECT', 'RED_SPOT_DIRECT',
    'SENSITIVITY_DIRECT', 'WRINKLE_DIRECT'
);
