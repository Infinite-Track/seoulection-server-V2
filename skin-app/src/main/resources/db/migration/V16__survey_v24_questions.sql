-- 통합본 V2.4(2026-10-23) 설문 문항을 데이터로 넣는다(V1 V33 이식). 스키마 변경 없음(V11 구조 그대로).
--
-- ⚠️ 옛 문항은 Flyway 가 아니라 기동 시 시더(SurveyMasterDataSeeder)가 넣는다. 새 DB(테스트컨테이너 포함)에서는 이 파일이
--    시더보다 먼저 돌아 아래 'update ... active = false' 가 0건이다 — 그래서 시더도 옛 14문항을 active = false 로 넣는다(같은 커밋).
--
-- * 지표 10개 × 필수 2문항(CORE·SITUATIONAL) = 20문항 + 여드름 결절 FLAG 1문항. 전부 새 키(_V24).
--   옛 16개 점수 문항은 뜻·척도가 달라졌으므로 덮어쓰지 않고 숨긴다(active = false). 리졸버는 같은 지표의
--   활성 문항에 답이 없는 사용자에 한해 숨긴 문항의 옛 답으로 계속 계산한다(V11).
-- * 선택지 점수: 좋을수록 100(0·25·50·75·100). "Not sure"는 value null(답하지 않은 것으로 센다).
-- * 점수 선택지는 exclusive = true — 웹이 이 플래그로 단독 선택(라디오)을 만든다.
-- * 비중: 주름만 70·30, 나머지 50·50. 정책 최소 답변 비중은 주름 0.3(한 문항만 답해도 계산), 나머지 0.5.
-- * 여드름 희석 방지: ACNE_CORE_V24의 Severe·Moderate 선택지에 상한 25 — 핵심 문항이 중등도 이상이면 빈도 문항이
--   좋아도 Bad(≤25)에 머문다(ACORN·FDA IGA 5단계와 Good/Okay/Bad를 맞추기 위함). 결절 FLAG의 "Two or more"는
--   상한 25 + 피부과 안내.
-- * tier: 보습·피부결·유분·민감 8문항은 CORE(항상 노출), 나머지는 PHOTO_SUBSTITUTE(사진 분석이 없을 때만) —
--   현재 웹 분기와 같다. 분석기별 필수 문항 분기는 후속(통합본 10장).
-- * 전부 on conflict do nothing — 어드민이 먼저 만들어 둔 행을 덮어쓰지 않는다.

insert into survey_question (question_key, title, sort_order, active, tier, feature_key, weight, role) values
    ('WATER_CORE_V24', 'In the past 7 days, how dry did your facial skin usually feel or look?', 20, true, 'CORE', 'water_score', 50, 'SCORE'),
    ('WATER_SITUATIONAL_V24', 'In the past 7 days, on how many days did you see flaking, peeling, or dry patches on your face before applying moisturizer?', 21, true, 'CORE', 'water_score', 50, 'SCORE'),
    ('ROUGH_CORE_V24', 'In the past 7 days, setting aside pores, pimples, and scars, how smooth and even did your skin surface look?', 22, true, 'CORE', 'rough_score', 50, 'SCORE'),
    ('ROUGH_SITUATIONAL_V24', 'In the past 7 days, when you lightly ran a clean finger over your bare cheek, how smooth did the surface usually feel? Ignore pimples and scar dents.', 23, true, 'CORE', 'rough_score', 50, 'SCORE'),
    ('OILY_INTENSITY_CORE_V24', 'In the past 7 days, by the middle of the day, how oily or shiny did your forehead, nose, and chin usually look?', 24, true, 'CORE', 'oily_intensity_score', 50, 'SCORE'),
    ('OILY_INTENSITY_SITUATIONAL_V24', 'In the past 7 days, by the middle of the day, how oily or shiny did your cheeks usually look?', 25, true, 'CORE', 'oily_intensity_score', 50, 'SCORE'),
    ('SENSITIVITY_CORE_V24', 'In the past 3 months, how often did your face sting or tingle after using skincare or makeup?', 26, true, 'CORE', 'sensitivity_score', 50, 'SCORE'),
    ('SENSITIVITY_SITUATIONAL_V24', 'In the past 3 months, how often did your face turn red, pink, purple, or deeper than your usual skin tone after using skincare or makeup?', 27, true, 'CORE', 'sensitivity_score', 50, 'SCORE'),
    ('BLACKHEAD_CORE_V24', 'Looking closely in the mirror, where do you usually see blackheads, and how many? (Blackheads are small dark plugs in open pores. Don''t count flat freckles, acne marks, or evenly spaced gray dots on the nose.)', 30, true, 'PHOTO_SUBSTITUTE', 'blackhead_score', 50, 'SCORE'),
    ('BLACKHEAD_SITUATIONAL_V24', 'Right now, roughly how many distinct blackheads can you count on your whole face?', 31, true, 'PHOTO_SUBSTITUTE', 'blackhead_score', 50, 'SCORE'),
    ('ACNE_CORE_V24', 'Which best describes your facial acne right now?', 32, true, 'PHOTO_SUBSTITUTE', 'acne_score', 50, 'SCORE'),
    ('ACNE_SITUATIONAL_V24', 'In the past 4 weeks, how often did new clogged pores or red pimples appear?', 33, true, 'PHOTO_SUBSTITUTE', 'acne_score', 50, 'SCORE'),
    ('ACNE_NODULE_FLAG_V24', 'Right now, how many large, deep, painful bumps do you have under the skin?', 34, true, 'PHOTO_SUBSTITUTE', 'acne_score', 0, 'FLAG'),
    ('RED_SPOT_CORE_V24', 'In the past 7 days, how much unwanted redness or color change did you usually see on your face? (It can look red, pink, purple, or deeper than your usual skin tone. Don''t count acne marks or flushing that fades within minutes.)', 35, true, 'PHOTO_SUBSTITUTE', 'red_spot_score', 50, 'SCORE'),
    ('RED_SPOT_SITUATIONAL_V24', 'In the past 7 days, on how many days was your face noticeably redder or changed in color, not right after exercise or washing?', 36, true, 'PHOTO_SUBSTITUTE', 'red_spot_score', 50, 'SCORE'),
    ('PORES_CORE_V24', 'Without makeup, how noticeable are the pores on your cheeks usually?', 37, true, 'PHOTO_SUBSTITUTE', 'pores_score', 50, 'SCORE'),
    ('PORES_SITUATIONAL_V24', 'Where on your face can you see enlarged pores?', 38, true, 'PHOTO_SUBSTITUTE', 'pores_score', 50, 'SCORE'),
    ('WRINKLE_CORE_V24', 'With your face relaxed, how are the lines or wrinkles in the most visible area among your forehead, between the brows, and around the eyes?', 39, true, 'PHOTO_SUBSTITUTE', 'wrinkle_score', 70, 'SCORE'),
    ('WRINKLE_SITUATIONAL_V24', 'After smiling or frowning, what happens to the lines when your face relaxes again?', 40, true, 'PHOTO_SUBSTITUTE', 'wrinkle_score', 30, 'SCORE'),
    ('MELANIN_CORE_V24', 'How much darker do the spots or patches on your face look compared with the surrounding skin? (Don''t rate your natural overall skin tone — only marks left by pimples, sun spots, freckles, or brown patches.)', 41, true, 'PHOTO_SUBSTITUTE', 'melanin_score', 50, 'SCORE'),
    ('MELANIN_SITUATIONAL_V24', 'How much of your face do those darker spots or patches cover?', 42, true, 'PHOTO_SUBSTITUTE', 'melanin_score', 50, 'SCORE')
on conflict (question_key) do nothing;

insert into survey_option (question_key, code, label, value, sort_order, exclusive, active, caps_feature_at, refer_dermatologist) values
    ('WATER_CORE_V24', 'EXTREMELY_DRY', 'Extremely dry — frequent cracking or flaking', 0, 1, true, true, null, false),
    ('WATER_CORE_V24', 'VERY_DRY', 'Very dry — clearly dry areas', 25, 2, true, true, null, false),
    ('WATER_CORE_V24', 'MODERATELY_DRY', 'Moderately dry', 50, 3, true, true, null, false),
    ('WATER_CORE_V24', 'SLIGHTLY_DRY', 'Slightly dry, now and then', 75, 4, true, true, null, false),
    ('WATER_CORE_V24', 'NOT_DRY', 'Not dry, comfortable', 100, 5, true, true, null, false),
    ('WATER_CORE_V24', 'NOT_SURE', 'Not sure', null, 6, true, true, null, false),
    ('WATER_SITUATIONAL_V24', 'EVERY_DAY', 'Every day', 0, 1, true, true, null, false),
    ('WATER_SITUATIONAL_V24', 'DAYS_5_6', '5–6 days', 25, 2, true, true, null, false),
    ('WATER_SITUATIONAL_V24', 'DAYS_3_4', '3–4 days', 50, 3, true, true, null, false),
    ('WATER_SITUATIONAL_V24', 'DAYS_1_2', '1–2 days', 75, 4, true, true, null, false),
    ('WATER_SITUATIONAL_V24', 'NONE', 'None', 100, 5, true, true, null, false),
    ('WATER_SITUATIONAL_V24', 'NOT_SURE', 'Not sure', null, 6, true, true, null, false),
    ('ROUGH_CORE_V24', 'VERY_ROUGH', 'Very rough, bumpy, or uneven', 0, 1, true, true, null, false),
    ('ROUGH_CORE_V24', 'CLEARLY_ROUGH', 'Clearly rough or uneven areas', 25, 2, true, true, null, false),
    ('ROUGH_CORE_V24', 'SLIGHTLY_ROUGH', 'Slightly rough or uneven', 50, 3, true, true, null, false),
    ('ROUGH_CORE_V24', 'MOSTLY_SMOOTH', 'Mostly smooth and even', 75, 4, true, true, null, false),
    ('ROUGH_CORE_V24', 'VERY_SMOOTH', 'Very smooth and even', 100, 5, true, true, null, false),
    ('ROUGH_CORE_V24', 'NOT_SURE', 'Not sure', null, 6, true, true, null, false),
    ('ROUGH_SITUATIONAL_V24', 'VERY_ROUGH', 'Very rough', 0, 1, true, true, null, false),
    ('ROUGH_SITUATIONAL_V24', 'CLEARLY_ROUGH', 'Clearly rough areas', 25, 2, true, true, null, false),
    ('ROUGH_SITUATIONAL_V24', 'SLIGHTLY_ROUGH', 'Slightly rough or slightly bumpy', 50, 3, true, true, null, false),
    ('ROUGH_SITUATIONAL_V24', 'MOSTLY_SMOOTH', 'Mostly smooth', 75, 4, true, true, null, false),
    ('ROUGH_SITUATIONAL_V24', 'VERY_SMOOTH', 'Very smooth', 100, 5, true, true, null, false),
    ('ROUGH_SITUATIONAL_V24', 'NOT_SURE', 'Not sure', null, 6, true, true, null, false),
    ('OILY_INTENSITY_CORE_V24', 'EXTREMELY_OILY', 'Extremely oily or greasy', 0, 1, true, true, null, false),
    ('OILY_INTENSITY_CORE_V24', 'NOTICEABLY_OILY', 'Noticeably oily', 25, 2, true, true, null, false),
    ('OILY_INTENSITY_CORE_V24', 'SLIGHTLY_OILY', 'Slightly oily', 50, 3, true, true, null, false),
    ('OILY_INTENSITY_CORE_V24', 'BARELY_OILY', 'Barely oily', 75, 4, true, true, null, false),
    ('OILY_INTENSITY_CORE_V24', 'NOT_OILY', 'Not oily or shiny at all', 100, 5, true, true, null, false),
    ('OILY_INTENSITY_CORE_V24', 'NOT_SURE', 'Not sure', null, 6, true, true, null, false),
    ('OILY_INTENSITY_SITUATIONAL_V24', 'EXTREMELY_OILY', 'Extremely oily or greasy', 0, 1, true, true, null, false),
    ('OILY_INTENSITY_SITUATIONAL_V24', 'NOTICEABLY_OILY', 'Noticeably oily', 25, 2, true, true, null, false),
    ('OILY_INTENSITY_SITUATIONAL_V24', 'SLIGHTLY_OILY', 'Slightly oily', 50, 3, true, true, null, false),
    ('OILY_INTENSITY_SITUATIONAL_V24', 'BARELY_OILY', 'Barely oily', 75, 4, true, true, null, false),
    ('OILY_INTENSITY_SITUATIONAL_V24', 'NOT_OILY', 'Not oily or shiny at all', 100, 5, true, true, null, false),
    ('OILY_INTENSITY_SITUATIONAL_V24', 'NOT_SURE', 'Not sure', null, 6, true, true, null, false),
    ('SENSITIVITY_CORE_V24', 'ALMOST_EVERY_TIME', 'Almost every time', 0, 1, true, true, null, false),
    ('SENSITIVITY_CORE_V24', 'OFTEN', 'Often', 25, 2, true, true, null, false),
    ('SENSITIVITY_CORE_V24', 'SOMETIMES', 'Sometimes', 50, 3, true, true, null, false),
    ('SENSITIVITY_CORE_V24', 'ONCE_OR_TWICE', 'Once or twice', 75, 4, true, true, null, false),
    ('SENSITIVITY_CORE_V24', 'NEVER', 'Never', 100, 5, true, true, null, false),
    ('SENSITIVITY_CORE_V24', 'NOT_SURE', 'Not sure', null, 6, true, true, null, false),
    ('SENSITIVITY_SITUATIONAL_V24', 'ALMOST_EVERY_TIME', 'Almost every time', 0, 1, true, true, null, false),
    ('SENSITIVITY_SITUATIONAL_V24', 'OFTEN', 'Often', 25, 2, true, true, null, false),
    ('SENSITIVITY_SITUATIONAL_V24', 'SOMETIMES', 'Sometimes', 50, 3, true, true, null, false),
    ('SENSITIVITY_SITUATIONAL_V24', 'ONCE_OR_TWICE', 'Once or twice', 75, 4, true, true, null, false),
    ('SENSITIVITY_SITUATIONAL_V24', 'NEVER', 'Never', 100, 5, true, true, null, false),
    ('SENSITIVITY_SITUATIONAL_V24', 'NOT_SURE', 'Not sure', null, 6, true, true, null, false),
    ('BLACKHEAD_CORE_V24', 'MANY_SEVERAL_AREAS', 'Many across several areas of my face', 0, 1, true, true, null, false),
    ('BLACKHEAD_CORE_V24', 'NOSE_AND_ONE_AREA', 'Many on my nose and one other area', 25, 2, true, true, null, false),
    ('BLACKHEAD_CORE_V24', 'SEVERAL_ON_NOSE', 'Several across most of my nose', 50, 3, true, true, null, false),
    ('BLACKHEAD_CORE_V24', 'FEW_ON_NOSE', 'A few on the tip or sides of my nose', 75, 4, true, true, null, false),
    ('BLACKHEAD_CORE_V24', 'NONE', 'None', 100, 5, true, true, null, false),
    ('BLACKHEAD_CORE_V24', 'NOT_SURE', 'Not sure', null, 6, true, true, null, false),
    ('BLACKHEAD_SITUATIONAL_V24', 'OVER_30', '31 or more', 0, 1, true, true, null, false),
    ('BLACKHEAD_SITUATIONAL_V24', 'COUNT_16_30', '16–30', 25, 2, true, true, null, false),
    ('BLACKHEAD_SITUATIONAL_V24', 'COUNT_6_15', '6–15', 50, 3, true, true, null, false),
    ('BLACKHEAD_SITUATIONAL_V24', 'COUNT_1_5', '1–5', 75, 4, true, true, null, false),
    ('BLACKHEAD_SITUATIONAL_V24', 'NONE', 'None', 100, 5, true, true, null, false),
    ('BLACKHEAD_SITUATIONAL_V24', 'NOT_SURE', 'Not sure', null, 6, true, true, null, false),
    ('ACNE_CORE_V24', 'SEVERE', 'Severe — many red or pus-filled pimples', 0, 1, true, true, 25, false),
    ('ACNE_CORE_V24', 'MODERATE', 'Moderate — clearly visible pimples in several areas', 25, 2, true, true, 25, false),
    ('ACNE_CORE_V24', 'MILD', 'Mild — a few small clogged pores or red pimples', 50, 3, true, true, null, false),
    ('ACNE_CORE_V24', 'ALMOST_CLEAR', 'Almost clear — only one or two small pimples', 75, 4, true, true, null, false),
    ('ACNE_CORE_V24', 'CLEAR', 'Clear — no pimples right now', 100, 5, true, true, null, false),
    ('ACNE_CORE_V24', 'NOT_SURE', 'Not sure', null, 6, true, true, null, false),
    ('ACNE_SITUATIONAL_V24', 'ALMOST_DAILY', 'Almost every day', 0, 1, true, true, null, false),
    ('ACNE_SITUATIONAL_V24', 'SEVERAL_A_WEEK', 'Several times a week', 25, 2, true, true, null, false),
    ('ACNE_SITUATIONAL_V24', 'ABOUT_WEEKLY', 'About once a week', 50, 3, true, true, null, false),
    ('ACNE_SITUATIONAL_V24', 'ONCE_TWICE_A_MONTH', 'Once or twice a month', 75, 4, true, true, null, false),
    ('ACNE_SITUATIONAL_V24', 'NONE', 'None', 100, 5, true, true, null, false),
    ('ACNE_SITUATIONAL_V24', 'NOT_SURE', 'Not sure', null, 6, true, true, null, false),
    ('ACNE_NODULE_FLAG_V24', 'NONE', 'None', null, 1, true, true, null, false),
    ('ACNE_NODULE_FLAG_V24', 'ONE', 'One', null, 2, true, true, null, false),
    ('ACNE_NODULE_FLAG_V24', 'TWO_OR_MORE', 'Two or more', null, 3, true, true, 25, true),
    ('ACNE_NODULE_FLAG_V24', 'NOT_SURE', 'Not sure', null, 4, true, true, null, false),
    ('RED_SPOT_CORE_V24', 'VERY_STRONG', 'Very strong and widespread', 0, 1, true, true, null, false),
    ('RED_SPOT_CORE_V24', 'LARGE_AREAS', 'Clearly visible over large areas', 25, 2, true, true, null, false),
    ('RED_SPOT_CORE_V24', 'SOME_AREAS', 'Clearly visible in some areas', 50, 3, true, true, null, false),
    ('RED_SPOT_CORE_V24', 'SLIGHT', 'Slightly visible if I look closely', 75, 4, true, true, null, false),
    ('RED_SPOT_CORE_V24', 'NONE', 'None', 100, 5, true, true, null, false),
    ('RED_SPOT_CORE_V24', 'NOT_SURE', 'Not sure', null, 6, true, true, null, false),
    ('RED_SPOT_SITUATIONAL_V24', 'DAYS_7', '7 days', 0, 1, true, true, null, false),
    ('RED_SPOT_SITUATIONAL_V24', 'DAYS_5_6', '5–6 days', 25, 2, true, true, null, false),
    ('RED_SPOT_SITUATIONAL_V24', 'DAYS_3_4', '3–4 days', 50, 3, true, true, null, false),
    ('RED_SPOT_SITUATIONAL_V24', 'DAYS_1_2', '1–2 days', 75, 4, true, true, null, false),
    ('RED_SPOT_SITUATIONAL_V24', 'DAYS_0', '0 days', 100, 5, true, true, null, false),
    ('RED_SPOT_SITUATIONAL_V24', 'NOT_SURE', 'Not sure', null, 6, true, true, null, false),
    ('PORES_CORE_V24', 'ARMS_LENGTH', 'Very obvious even at arm''s length', 0, 1, true, true, null, false),
    ('PORES_CORE_V24', 'ONE_FOOT', 'Clearly visible from about a foot away', 25, 2, true, true, null, false),
    ('PORES_CORE_V24', 'UP_CLOSE', 'Clearly visible up close to the mirror', 50, 3, true, true, null, false),
    ('PORES_CORE_V24', 'VERY_CLOSE', 'Only slightly visible when I look very closely', 75, 4, true, true, null, false),
    ('PORES_CORE_V24', 'BARELY', 'Barely visible even up close', 100, 5, true, true, null, false),
    ('PORES_CORE_V24', 'NOT_SURE', 'Not sure', null, 6, true, true, null, false),
    ('PORES_SITUATIONAL_V24', 'SEVERAL_AREAS', 'Cheeks, nose, and also forehead or chin', 0, 1, true, true, null, false),
    ('PORES_SITUATIONAL_V24', 'NOSE_AND_INNER_CHEEKS', 'Nose and the inner cheeks next to it', 25, 2, true, true, null, false),
    ('PORES_SITUATIONAL_V24', 'MOSTLY_NOSE', 'Mostly just my nose', 50, 3, true, true, null, false),
    ('PORES_SITUATIONAL_V24', 'SMALL_AREA_OF_NOSE', 'Only a small area of my nose', 75, 4, true, true, null, false),
    ('PORES_SITUATIONAL_V24', 'BARELY', 'Barely anywhere', 100, 5, true, true, null, false),
    ('PORES_SITUATIONAL_V24', 'NOT_SURE', 'Not sure', null, 6, true, true, null, false),
    ('WRINKLE_CORE_V24', 'SEVERAL_DEEP', 'Several deep, clearly visible wrinkles', 0, 1, true, true, null, false),
    ('WRINKLE_CORE_V24', 'CLEAR', 'Clearly visible wrinkles', 25, 2, true, true, null, false),
    ('WRINKLE_CORE_V24', 'SEVERAL_SHALLOW', 'Several shallow lines', 50, 3, true, true, null, false),
    ('WRINKLE_CORE_V24', 'FEW_FINE', 'A few fine lines if I look closely', 75, 4, true, true, null, false),
    ('WRINKLE_CORE_V24', 'BARELY', 'Barely any', 100, 5, true, true, null, false),
    ('WRINKLE_CORE_V24', 'NOT_SURE', 'Not sure', null, 6, true, true, null, false),
    ('WRINKLE_SITUATIONAL_V24', 'SEVERAL_DEEP_REMAIN', 'Several deep lines remain', 0, 1, true, true, null, false),
    ('WRINKLE_SITUATIONAL_V24', 'SEVERAL_REMAIN', 'Several lines clearly remain', 25, 2, true, true, null, false),
    ('WRINKLE_SITUATIONAL_V24', 'FEW_FAINT_REMAIN', 'A few faint lines remain', 50, 3, true, true, null, false),
    ('WRINKLE_SITUATIONAL_V24', 'FADE_BRIEFLY', 'Very faint lines remain briefly, then fade', 75, 4, true, true, null, false),
    ('WRINKLE_SITUATIONAL_V24', 'DISAPPEAR', 'They disappear when my face relaxes', 100, 5, true, true, null, false),
    ('WRINKLE_SITUATIONAL_V24', 'NOT_SURE', 'Not sure', null, 6, true, true, null, false),
    ('MELANIN_CORE_V24', 'VERY_STRONG', 'Very strong difference', 0, 1, true, true, null, false),
    ('MELANIN_CORE_V24', 'CLEAR', 'Clear difference', 25, 2, true, true, null, false),
    ('MELANIN_CORE_V24', 'SOME', 'Some difference', 50, 3, true, true, null, false),
    ('MELANIN_CORE_V24', 'FAINT', 'Faint difference if I look closely', 75, 4, true, true, null, false),
    ('MELANIN_CORE_V24', 'NONE', 'No difference', 100, 5, true, true, null, false),
    ('MELANIN_CORE_V24', 'NOT_SURE', 'Not sure', null, 6, true, true, null, false),
    ('MELANIN_SITUATIONAL_V24', 'OVER_HALF', 'More than half of my face', 0, 1, true, true, null, false),
    ('MELANIN_SITUATIONAL_V24', 'QUARTER_TO_HALF', 'About a quarter to a half', 25, 2, true, true, null, false),
    ('MELANIN_SITUATIONAL_V24', 'UNDER_QUARTER_SEVERAL', 'Less than a quarter, but in several areas', 50, 3, true, true, null, false),
    ('MELANIN_SITUATIONAL_V24', 'FEW_SMALL_AREA', 'A few in a small area', 75, 4, true, true, null, false),
    ('MELANIN_SITUATIONAL_V24', 'NONE', 'None', 100, 5, true, true, null, false),
    ('MELANIN_SITUATIONAL_V24', 'NOT_SURE', 'Not sure', null, 6, true, true, null, false)
on conflict (question_key, code) do nothing;

-- 자기 선언 피부타입에 "잘 모르겠다"를 둔다(value 없음). 리졸버가 NOT_SURE를 null 피부타입으로 바꾼다(같은 커밋).
-- V2 에는 V6 이 점수 문항에만 NOT_SURE 를 넣었고 V9 가 전부 껐으므로 여기서 새로 넣는다.
insert into survey_option (question_key, code, label, value, sort_order, exclusive, active)
values ('SKIN_TYPE_CHECK', 'NOT_SURE', 'Not sure', null, 5, true, true)
on conflict (question_key, code) do nothing;

-- 옛 점수 문항 16개는 숨긴다. AVOIDANCE·AVOID_INGREDIENT·SKIN_TYPE_CHECK는 그대로(키·계약 유지).
update survey_question set active = false where question_key in (
    'WATER_DIRECT', 'WATER_SITUATIONAL', 'ROUGH_DIRECT', 'ROUGH_SITUATIONAL',
    'OILY_INTENSITY_DIRECT', 'OILY_INTENSITY_SITUATIONAL', 'SENSITIVITY_DIRECT', 'SENSITIVITY_SITUATIONAL',
    'PORES_DIRECT', 'BLACKHEAD_DIRECT', 'MELANIN_DIRECT', 'ACNE_DIRECT', 'RED_SPOT_DIRECT', 'WRINKLE_DIRECT'
);

-- 공통 문항 순서: 점수 문항(20~42) 뒤에 피부타입 자기선언과 기피 성분을 둔다. 전에는 10·11이라 새 설문의
-- 첫 화면이 "피부타입은?"으로 시작했다 — 피부 상태를 떠올린 뒤에 묻는 편이 답하기 쉽고, 계산형 피부타입의
-- 비교용이라는 역할과도 맞는다. AVOIDANCE(1)는 건강 문항이라 웹이 따로 묻는다.
update survey_question set sort_order = 50 where question_key = 'SKIN_TYPE_CHECK';
update survey_question set sort_order = 51 where question_key = 'AVOID_INGREDIENT';

-- 정책값. 설문이 원천인 CORE 4지표만 25/75로 바꾼다(기존 bad ≤ 0.33 · good ≥ 1.0은 Good이 사실상 안 나옴).
-- 사진이 원천인 6지표의 경계(사진 점수 분포의 P30/P70, 예: acne 0.95/1.0)는 건드리지 않는다 — 설문 25/75와 10점 넘게
-- 차이 나서 공통 경계로 바꾸면 회원의 사진 판정이 전부 Good이 된다. 출처별 경계 분리(후속 V19) 뒤에 설문 경계를 넣는다.
update skin_score_policy set bad_boundary = 0.25, good_boundary = 0.75
where feature_key in ('water_score', 'rough_score', 'oily_intensity_score', 'sensitivity_score');
-- 주름 70·30: SITUATIONAL(30)만 답해도 계산되게.
update skin_score_policy set min_answered_weight = 0.3 where feature_key = 'wrinkle_score';
