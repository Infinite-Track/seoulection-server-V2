-- 화면 문구를 영어로 통일한다(설문 마스터 + 이미 저장된 피부 리포트).
--
-- 🔴 왜 마이그레이션이 필요한가 — SurveyMasterDataSeeder 는 <b>절대 덮어쓰지 않는다</b>
--    (ON CONFLICT DO NOTHING). 관리자가 어드민에서 고친 문구를 재기동 때마다 되돌리지 않으려는
--    의도적인 설계다. 그래서 시더의 라벨만 영어로 바꾸면 <b>새 DB에서만</b> 영어가 되고,
--    이미 시드된 환경(운영·기존 로컬)은 한국어인 채로 남는다. 이 파일이 그 행들을 옮긴다.
--
-- ⚠️ 이 update 는 어드민에서 손댄 문구도 함께 덮어쓴다. 언어 전환은 한 번에 끝나야 화면에
--    두 언어가 섞이지 않으므로 그게 의도다. 이후의 문구 수정은 다시 어드민이 주인이다.
--
-- 재실행돼도 결과가 같다(멱등). 없는 코드는 조용히 지나간다 — 관리자가 지운 선택지에서 실패하지 않는다.

update survey_question as t
set title = v.title
from (values
    ('AVOIDANCE', 'Any of these apply to you?'),
    ('WATER_DIRECT', 'How would you describe your skin''s hydration?'),
    ('ROUGH_DIRECT', 'How would you describe your skin texture?'),
    ('PORES_DIRECT', 'How visible are your pores?'),
    ('WATER_SITUATIONAL', 'How does your skin feel 30 minutes after cleansing, before applying any products?'),
    ('ROUGH_SITUATIONAL', 'When you apply foundation or sunscreen, does it sit evenly, or does it lift in certain areas?'),
    ('PORES_SITUATIONAL', 'Looking in a mirror at arm''s length, where can you see your pores?'),
    ('SKIN_TYPE_CHECK', 'What''s your skin type?'),
    ('BLACKHEAD_DIRECT', 'How would you describe the blackheads on your face?'),
    ('MELANIN_DIRECT', 'How would you describe pigmentation on your face?'),
    ('ACNE_DIRECT', 'How would you describe your current acne?'),
    ('OILY_INTENSITY_DIRECT', 'After your normal skincare routine (or makeup), how soon does your skin start looking shiny or oily — especially in the T-zone?'),
    ('RED_SPOT_DIRECT', 'How would you describe redness on your face at rest?'),
    ('SENSITIVITY_DIRECT', 'How does your skin react to new products?'),
    ('WRINKLE_DIRECT', 'How would you describe your wrinkles at rest vs. in expression?')
) as v(question_key, title)
where t.question_key = v.question_key;

update survey_option as t
set label = v.label
from (values
    ('AVOIDANCE', 'PREGNANT', 'I am currently pregnant.'),
    ('AVOIDANCE', 'BREASTFEEDING', 'I am currently breastfeeding.'),
    ('AVOIDANCE', 'FRAGRANCE_ALLERGY', 'I have a fragrance allergy or prefer fragrance-free products.'),
    ('AVOIDANCE', 'ALCOHOL_SENSITIVE', 'My skin is sensitive to alcohol-based skincare products, or I prefer to avoid them.'),
    ('AVOIDANCE', 'NONE', 'None of the above.'),
    ('AVOIDANCE', 'PREFER_NOT_TO_SAY', 'Prefer not to say.'),
    ('WATER_DIRECT', 'WATER_VERY_DRY', 'Very dry — often tight or flaky'),
    ('WATER_DIRECT', 'WATER_SOMEWHAT_DRY', 'Somewhat dry'),
    ('WATER_DIRECT', 'WATER_BALANCED', 'Well balanced'),
    ('WATER_DIRECT', 'WATER_WELL_HYDRATED', 'Well hydrated — rarely feels dry'),
    ('ROUGH_DIRECT', 'ROUGH_BUMPY', 'Rough or bumpy'),
    ('ROUGH_DIRECT', 'ROUGH_UNEVEN', 'Uneven in some areas'),
    ('ROUGH_DIRECT', 'ROUGH_MOSTLY_SMOOTH', 'Mostly smooth'),
    ('ROUGH_DIRECT', 'ROUGH_VERY_SMOOTH', 'Very smooth'),
    ('PORES_DIRECT', 'PORES_VERY_VISIBLE', 'Very visible across my face'),
    ('PORES_DIRECT', 'PORES_NOSE_AND_CHEEKS', 'Visible on my nose and cheeks'),
    ('PORES_DIRECT', 'PORES_SLIGHTLY_NOSE', 'Slightly visible on my nose'),
    ('PORES_DIRECT', 'PORES_BARELY_VISIBLE', 'Barely visible'),
    ('WATER_SITUATIONAL', 'WATER_SIT_TIGHT_STINGING', 'Very tight, sometimes stinging'),
    ('WATER_SITUATIONAL', 'WATER_SIT_SLIGHTLY_TIGHT', 'Slightly tight'),
    ('WATER_SITUATIONAL', 'WATER_SIT_COMFORTABLE', 'Comfortable'),
    ('WATER_SITUATIONAL', 'WATER_SIT_SOFT_MOIST', 'Still soft and moist'),
    ('ROUGH_SITUATIONAL', 'ROUGH_SIT_LIFTS_SEVERAL_AREAS', 'Lifts or flakes across several areas — T-zone, cheeks, around the mouth'),
    ('ROUGH_SITUATIONAL', 'ROUGH_SIT_LIFTS_ONE_OR_TWO', 'Lifts in one or two spots — around the nose or mouth'),
    ('ROUGH_SITUATIONAL', 'ROUGH_SIT_MOSTLY_EVEN', 'Mostly even, with slight lifting in dry spots'),
    ('ROUGH_SITUATIONAL', 'ROUGH_SIT_EVEN', 'Sits evenly everywhere'),
    ('PORES_SITUATIONAL', 'PORES_SIT_MOST_OF_FACE', 'Most of my face'),
    ('PORES_SITUATIONAL', 'PORES_SIT_NOSE_AND_CHEEKS', 'My nose and cheeks'),
    ('PORES_SITUATIONAL', 'PORES_SIT_NOSE_ONLY', 'My nose only'),
    ('PORES_SITUATIONAL', 'PORES_SIT_BARELY_VISIBLE', 'Barely visible anywhere'),
    ('SKIN_TYPE_CHECK', 'DRY', 'Dry'),
    ('SKIN_TYPE_CHECK', 'OILY', 'Oily'),
    ('SKIN_TYPE_CHECK', 'COMBINATION', 'Combination'),
    ('SKIN_TYPE_CHECK', 'NORMAL', 'Normal'),
    ('SKIN_TYPE_CHECK', 'NOT_SURE', 'Not sure'),
    ('BLACKHEAD_DIRECT', 'BLACKHEAD_WIDESPREAD', 'Densely spread across my face — nose, cheeks, and forehead'),
    ('BLACKHEAD_DIRECT', 'BLACKHEAD_NOSE_AND_BROW', 'Across my whole nose and up between my brows'),
    ('BLACKHEAD_DIRECT', 'BLACKHEAD_NOSE_ONLY', 'All over my nose, including the sides, but barely anywhere else'),
    ('BLACKHEAD_DIRECT', 'BLACKHEAD_FEW_ON_TIP', 'Just a few small ones on the tip or sides of my nose'),
    ('BLACKHEAD_DIRECT', 'BLACKHEAD_BARELY_VISIBLE', 'Barely visible even up close'),
    ('MELANIN_DIRECT', 'MELANIN_SEVERE_PATCHY', 'Several dark patches larger than a coin, and my tone looks blotchy overall'),
    ('MELANIN_DIRECT', 'MELANIN_MANY_DARK_SPOTS', 'Five or more pea-sized spots that are clearly dark'),
    ('MELANIN_DIRECT', 'MELANIN_SOME_DARK_SPOTS', 'About three to five spots, somewhat dark'),
    ('MELANIN_DIRECT', 'MELANIN_FEW_LIGHT_SPOTS', 'One or two small spots, light in color'),
    ('MELANIN_DIRECT', 'MELANIN_EVEN_TONE', 'Almost no spots — my tone is even'),
    ('ACNE_DIRECT', 'ACNE_SEVERE_INFLAMED', 'Five or more inflamed pimples (red and sore), or clustered areas'),
    ('ACNE_DIRECT', 'ACNE_MODERATE', 'Two to four inflamed pimples'),
    ('ACNE_DIRECT', 'ACNE_MILD', 'About one inflamed pimple'),
    ('ACNE_DIRECT', 'ACNE_WHITEHEADS_ONLY', 'No inflammation — just a few whiteheads or tiny bumps'),
    ('ACNE_DIRECT', 'ACNE_CLEAR', 'Almost no acne'),
    ('OILY_INTENSITY_DIRECT', 'OILY_WITHIN_1H', 'Within an hour, my T-zone or whole face starts to shine'),
    ('OILY_INTENSITY_DIRECT', 'OILY_BY_LUNCH', 'Around lunchtime (3–4 hours in), my T-zone is noticeably shiny'),
    ('OILY_INTENSITY_DIRECT', 'OILY_LATE_AFTERNOON', 'Not until late afternoon (6+ hours), and only slightly'),
    ('OILY_INTENSITY_DIRECT', 'OILY_RARELY', 'Barely shiny even by the end of the day'),
    ('OILY_INTENSITY_DIRECT', 'OILY_DRY_INSTEAD', 'I feel dryness or tightness more often than shine'),
    ('RED_SPOT_DIRECT', 'RED_SPOT_VISIBLE_VESSELS', 'Visible capillaries or constant redness that makeup can''t cover'),
    ('RED_SPOT_DIRECT', 'RED_SPOT_OVERALL_CHEEKS', 'My cheeks are red overall, so I often use a green-tone base'),
    ('RED_SPOT_DIRECT', 'RED_SPOT_PARTIAL_VISIBLE', 'Noticeable redness on part of my cheeks or the tip of my nose'),
    ('RED_SPOT_DIRECT', 'RED_SPOT_SLIGHT', 'A little faint redness in certain spots'),
    ('RED_SPOT_DIRECT', 'RED_SPOT_EVEN_TONE', 'Almost no redness — my tone is even'),
    ('SENSITIVITY_DIRECT', 'SENSITIVITY_FREQUENT_REACTION', 'Most new products cause stinging, burning, redness, or breakouts'),
    ('SENSITIVITY_DIRECT', 'SENSITIVITY_SPECIFIC_INGREDIENTS', 'I often react to specific ingredients like fragrance, alcohol, or strong acids'),
    ('SENSITIVITY_DIRECT', 'SENSITIVITY_OCCASIONAL', 'Occasionally a particular product causes a reaction'),
    ('SENSITIVITY_DIRECT', 'SENSITIVITY_STRONG_PRODUCTS_ONLY', 'Only very rarely, and only with harsh products such as high-strength retinol or peels'),
    ('SENSITIVITY_DIRECT', 'SENSITIVITY_NO_REACTION', 'Almost everything works on me without irritation'),
    ('WRINKLE_DIRECT', 'WRINKLE_DEEP_AT_REST', 'Deep lines stay clearly etched even when my face is relaxed'),
    ('WRINKLE_DIRECT', 'WRINKLE_SHALLOW_AT_REST', 'Fine lines are visible even at rest'),
    ('WRINKLE_DIRECT', 'WRINKLE_DEEP_ON_EXPRESSION', 'Lines crease deeply when I smile or frown, and linger a little afterward'),
    ('WRINKLE_DIRECT', 'WRINKLE_SLIGHT_ON_EXPRESSION', 'Lines show only when I smile or frown, not otherwise'),
    ('WRINKLE_DIRECT', 'WRINKLE_BARELY_VISIBLE', 'Barely any lines, whatever expression I make')
) as v(question_key, code, label)
where t.question_key = v.question_key and t.code = v.code;

-- 이미 저장된 피부 리포트의 한글 표기. skin_type 과 categories(jsonb) 안의 label 은 분석 시점에
-- 그대로 굳어 있어서, enum 만 영어로 바꾸면 <b>과거 리포트는 계속 한국어로 보인다</b>.
-- 머신 코드(skin_type_code, categories[].key)는 계약이라 건드리지 않는다 — 표기만 옮긴다.
update skin_report
set skin_type = case skin_type
    when '건성' then 'Dry'
    when '지성' then 'Oily'
    when '복합성' then 'Combination'
    when '중성' then 'Normal'
    when '민감성' then 'Sensitive'
    else skin_type
end
where skin_type in ('건성', '지성', '복합성', '중성', '민감성');

update skin_report as r
set categories = (
    select jsonb_agg(
        case when m.label is null then elem
             else jsonb_set(elem, '{label}', to_jsonb(m.label))
        end
        order by ord
    )
    from jsonb_array_elements(r.categories) with ordinality as e(elem, ord)
    left join (values
        ('water_score', 'Hydration'),
        ('oily_intensity_score', 'Oiliness'),
        ('pores_score', 'Pores'),
        ('blackhead_score', 'Blackheads'),
        ('acne_score', 'Acne'),
        ('wrinkle_score', 'Wrinkles'),
        ('sensitivity_score', 'Sensitivity'),
        ('melanin_score', 'Pigmentation'),
        ('rough_score', 'Texture'),
        ('red_spot_score', 'Redness')
    ) as m(key, label) on m.key = e.elem->>'key'
)
where jsonb_typeof(r.categories) = 'array' and jsonb_array_length(r.categories) > 0;
