package com.seoulection.survey.infrastructure;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 설문 문항·선택지 마스터의 <b>초기 시드</b>. AVOIDANCE는 옛 {@code AvoidanceFlag} enum 상수를 그대로 행으로
 * 옮긴 것이라 {@code code == 옛 enum 상수명}이고, <b>이미 저장된 jsonb 응답과 100% 호환</b>된다.
 *
 * <p>CONCERN(ACNE/PORES 2개뿐이던 옛 피부 고민 문항)은 여기서 완전히 빠졌다 — 자가진단 문항 14개로
 * 대체됐다. {@link com.seoulection.survey.domain.entity.SurveyQuestionTier#CORE}(AVOIDANCE, WATER/ROUGH/
 * PORES 각 2개 + SKIN_TYPE_CHECK, 총 8개)는 언제나 노출되고, {@link
 * com.seoulection.survey.domain.entity.SurveyQuestionTier#PHOTO_SUBSTITUTE}(BLACKHEAD/MELANIN/ACNE/
 * OILY_INTENSITY/RED_SPOT/SENSITIVITY/WRINKLE, 총 7개)는 사진 분석이 없는 "설문만" 경로에서만 필요하다 —
 * 사진이 있으면 그 특징 점수는 사진에서 나오고 이 문항의 답은 안 쓰인다(recommendation-server의
 * {@code merge_user_features}가 사진을 우선한다). 각 선택지의 {@code value}(0~100)가 그 점수의 원천이 된다.
 *
 * <p><b>왜 앱 기동 시점인가:</b> 이 저장소엔 Flyway가 없고 스키마는 {@code ddl-auto=update}로 만들어진다.
 * {@code postgres-init/}는 <b>볼륨이 비어 있을 때 한 번만</b> 실행되므로 기존 로컬 DB와 Testcontainers(매번 새 컨테이너,
 * init 마운트 없음) 양쪽을 커버하지 못한다. 기동 시 멱등 시드가 세 경우를 모두 덮는 유일한 방법이다.
 *
 * <p>⚠️ <b>절대 덮어쓰지 않는다</b>({@code ON CONFLICT DO NOTHING}). 관리자가 어드민에서 고친 문구·순서·활성 여부를
 * 재기동 때마다 되돌려버리면 CRUD 자체가 무의미해진다. 없는 행만 채운다. <b>그래서 CONCERN을 이미 시드한
 * 환경에서는 이 파일만 고쳐선 옛 문항이 안 사라진다</b> — 실제로 배포된 환경이 있다면 별도 정리(DELETE)가 필요하다.
 */
@Component
@RequiredArgsConstructor
public class SurveyMasterDataSeeder implements ApplicationRunner {

    /** {@code (questionKey, code, label, value, sortOrder, exclusive)} — value는 0~100 점수, 카테고리성 선택지는 null. */
    private record SeedOption(String questionKey, String code, String label,
                              Integer value, int sortOrder, boolean exclusive) {
    }

    private static final List<SeedOption> SEED_OPTIONS = List.of(
            // ── AVOIDANCE(회피 성분/상태) — 기존 5개는 그대로, PREFER_NOT_TO_SAY만 새로 추가한다 ──
            new SeedOption("AVOIDANCE", "PREGNANT",
                    "I am currently pregnant.", null, 1, false),
            new SeedOption("AVOIDANCE", "BREASTFEEDING",
                    "I am currently breastfeeding.", null, 2, false),
            new SeedOption("AVOIDANCE", "FRAGRANCE_ALLERGY",
                    "I have a fragrance allergy or prefer fragrance-free products.", null, 3, false),
            new SeedOption("AVOIDANCE", "ALCOHOL_SENSITIVE",
                    "My skin is sensitive to alcohol-based skincare products, or I prefer to avoid them.", null, 4, false),
            // 옛 AvoidanceFlag.NONE의 "단독 선택" 규칙이 이 컬럼으로 옮겨왔다.
            new SeedOption("AVOIDANCE", "NONE",
                    "None of the above.", null, 5, true),
            // NONE(해당 없음, 적극적 확인)과 다르다 — 이건 "밝히고 싶지 않다"는 비공개 의사다. 합치면
            // 안 되는 이유: 나중에 이 코드로 임신 위험 성분을 걸러내게 되면(hard_filter.py), 임신인데
            // 밝히기 싫어 응답 안 한 사람이 NONE과 똑같이 "임신 아님"으로 계산돼 위험 성분 제품을
            // 추천받을 수 있다. 익명 저장된 민감정보를 잘못 다뤄 되돌렸던 SEOUL-159/160과 같은 종류의 위험.
            new SeedOption("AVOIDANCE", "PREFER_NOT_TO_SAY",
                    "Prefer not to say.", null, 6, true),

            // ── WATER_DIRECT(Q1, 수분·직접) ──
            new SeedOption("WATER_DIRECT", "WATER_VERY_DRY",
                    "Very dry — often tight or flaky", 0, 1, true),
            new SeedOption("WATER_DIRECT", "WATER_SOMEWHAT_DRY",
                    "Somewhat dry", 33, 2, true),
            new SeedOption("WATER_DIRECT", "WATER_BALANCED",
                    "Well balanced", 66, 3, true),
            new SeedOption("WATER_DIRECT", "WATER_WELL_HYDRATED",
                    "Well hydrated — rarely feels dry", 100, 4, true),

            // ── ROUGH_DIRECT(Q2, 거칠기·직접) ──
            new SeedOption("ROUGH_DIRECT", "ROUGH_BUMPY",
                    "Rough or bumpy", 0, 1, true),
            new SeedOption("ROUGH_DIRECT", "ROUGH_UNEVEN",
                    "Uneven in some areas", 33, 2, true),
            new SeedOption("ROUGH_DIRECT", "ROUGH_MOSTLY_SMOOTH",
                    "Mostly smooth", 66, 3, true),
            new SeedOption("ROUGH_DIRECT", "ROUGH_VERY_SMOOTH",
                    "Very smooth", 100, 4, true),

            // ── PORES_DIRECT(Q3, 모공·직접) ──
            new SeedOption("PORES_DIRECT", "PORES_VERY_VISIBLE",
                    "Very visible across my face", 0, 1, true),
            new SeedOption("PORES_DIRECT", "PORES_NOSE_AND_CHEEKS",
                    "Visible on my nose and cheeks", 33, 2, true),
            new SeedOption("PORES_DIRECT", "PORES_SLIGHTLY_NOSE",
                    "Slightly visible on my nose", 66, 3, true),
            new SeedOption("PORES_DIRECT", "PORES_BARELY_VISIBLE",
                    "Barely visible", 100, 4, true),

            // ── WATER_SITUATIONAL(Q4, 수분·상황) ──
            new SeedOption("WATER_SITUATIONAL", "WATER_SIT_TIGHT_STINGING",
                    "Very tight, sometimes stinging", 0, 1, true),
            new SeedOption("WATER_SITUATIONAL", "WATER_SIT_SLIGHTLY_TIGHT",
                    "Slightly tight", 33, 2, true),
            new SeedOption("WATER_SITUATIONAL", "WATER_SIT_COMFORTABLE",
                    "Comfortable", 66, 3, true),
            new SeedOption("WATER_SITUATIONAL", "WATER_SIT_SOFT_MOIST",
                    "Still soft and moist", 100, 4, true),

            // ── ROUGH_SITUATIONAL(Q5, 거칠기·메이크업) ──
            new SeedOption("ROUGH_SITUATIONAL", "ROUGH_SIT_LIFTS_SEVERAL_AREAS",
                    "Lifts or flakes across several areas — T-zone, cheeks, around the mouth", 0, 1, true),
            new SeedOption("ROUGH_SITUATIONAL", "ROUGH_SIT_LIFTS_ONE_OR_TWO",
                    "Lifts in one or two spots — around the nose or mouth", 33, 2, true),
            new SeedOption("ROUGH_SITUATIONAL", "ROUGH_SIT_MOSTLY_EVEN",
                    "Mostly even, with slight lifting in dry spots", 66, 3, true),
            new SeedOption("ROUGH_SITUATIONAL", "ROUGH_SIT_EVEN",
                    "Sits evenly everywhere", 100, 4, true),

            // ── PORES_SITUATIONAL(Q6, 모공·상황) ──
            new SeedOption("PORES_SITUATIONAL", "PORES_SIT_MOST_OF_FACE",
                    "Most of my face", 0, 1, true),
            new SeedOption("PORES_SITUATIONAL", "PORES_SIT_NOSE_AND_CHEEKS",
                    "My nose and cheeks", 33, 2, true),
            new SeedOption("PORES_SITUATIONAL", "PORES_SIT_NOSE_ONLY",
                    "My nose only", 66, 3, true),
            new SeedOption("PORES_SITUATIONAL", "PORES_SIT_BARELY_VISIBLE",
                    "Barely visible anywhere", 100, 4, true),

            // ── SKIN_TYPE_CHECK(Q7, 피부타입·검증용) — 점수가 아니라 피부타입 코드다. value 없음 ──
            new SeedOption("SKIN_TYPE_CHECK", "DRY",
                    "Dry", null, 1, true),
            new SeedOption("SKIN_TYPE_CHECK", "OILY",
                    "Oily", null, 2, true),
            new SeedOption("SKIN_TYPE_CHECK", "COMBINATION",
                    "Combination", null, 3, true),
            new SeedOption("SKIN_TYPE_CHECK", "NORMAL",
                    "Normal", null, 4, true),
            new SeedOption("SKIN_TYPE_CHECK", "NOT_SURE",
                    "Not sure", null, 5, true),

            // ══ 여기부터 PHOTO_SUBSTITUTE(Q8~Q14) — 사진 분석이 있으면 계산에서 안 쓰인다.
            //    "설문만" 경로(사진 없음)에서만 실제로 값이 된다. ══

            // ── BLACKHEAD_DIRECT(Q8, 블랙헤드) ──
            new SeedOption("BLACKHEAD_DIRECT", "BLACKHEAD_WIDESPREAD",
                    "Densely spread across my face — nose, cheeks, and forehead", 0, 1, true),
            new SeedOption("BLACKHEAD_DIRECT", "BLACKHEAD_NOSE_AND_BROW",
                    "Across my whole nose and up between my brows", 25, 2, true),
            new SeedOption("BLACKHEAD_DIRECT", "BLACKHEAD_NOSE_ONLY",
                    "All over my nose, including the sides, but barely anywhere else", 50, 3, true),
            new SeedOption("BLACKHEAD_DIRECT", "BLACKHEAD_FEW_ON_TIP",
                    "Just a few small ones on the tip or sides of my nose", 75, 4, true),
            new SeedOption("BLACKHEAD_DIRECT", "BLACKHEAD_BARELY_VISIBLE",
                    "Barely visible even up close", 100, 5, true),

            // ── MELANIN_DIRECT(Q9, 멜라닌·색소침착) ──
            new SeedOption("MELANIN_DIRECT", "MELANIN_SEVERE_PATCHY",
                    "Several dark patches larger than a coin, and my tone looks blotchy overall", 0, 1, true),
            new SeedOption("MELANIN_DIRECT", "MELANIN_MANY_DARK_SPOTS",
                    "Five or more pea-sized spots that are clearly dark", 25, 2, true),
            new SeedOption("MELANIN_DIRECT", "MELANIN_SOME_DARK_SPOTS",
                    "About three to five spots, somewhat dark", 50, 3, true),
            new SeedOption("MELANIN_DIRECT", "MELANIN_FEW_LIGHT_SPOTS",
                    "One or two small spots, light in color", 75, 4, true),
            new SeedOption("MELANIN_DIRECT", "MELANIN_EVEN_TONE",
                    "Almost no spots — my tone is even", 100, 5, true),

            // ── ACNE_DIRECT(Q10, 여드름) ──
            new SeedOption("ACNE_DIRECT", "ACNE_SEVERE_INFLAMED",
                    "Five or more inflamed pimples (red and sore), or clustered areas", 0, 1, true),
            new SeedOption("ACNE_DIRECT", "ACNE_MODERATE",
                    "Two to four inflamed pimples", 25, 2, true),
            new SeedOption("ACNE_DIRECT", "ACNE_MILD",
                    "About one inflamed pimple", 50, 3, true),
            new SeedOption("ACNE_DIRECT", "ACNE_WHITEHEADS_ONLY",
                    "No inflammation — just a few whiteheads or tiny bumps", 75, 4, true),
            new SeedOption("ACNE_DIRECT", "ACNE_CLEAR",
                    "Almost no acne", 100, 5, true),

            // ── OILY_INTENSITY_DIRECT(Q11, 유분/번들거림) ──
            new SeedOption("OILY_INTENSITY_DIRECT", "OILY_WITHIN_1H",
                    "Within an hour, my T-zone or whole face starts to shine", 0, 1, true),
            new SeedOption("OILY_INTENSITY_DIRECT", "OILY_BY_LUNCH",
                    "Around lunchtime (3–4 hours in), my T-zone is noticeably shiny", 25, 2, true),
            new SeedOption("OILY_INTENSITY_DIRECT", "OILY_LATE_AFTERNOON",
                    "Not until late afternoon (6+ hours), and only slightly", 50, 3, true),
            new SeedOption("OILY_INTENSITY_DIRECT", "OILY_RARELY",
                    "Barely shiny even by the end of the day", 75, 4, true),
            new SeedOption("OILY_INTENSITY_DIRECT", "OILY_DRY_INSTEAD",
                    "I feel dryness or tightness more often than shine", 100, 5, true),

            // ── RED_SPOT_DIRECT(Q12, 레드스팟·붉은기) ──
            new SeedOption("RED_SPOT_DIRECT", "RED_SPOT_VISIBLE_VESSELS",
                    "Visible capillaries or constant redness that makeup can't cover", 0, 1, true),
            new SeedOption("RED_SPOT_DIRECT", "RED_SPOT_OVERALL_CHEEKS",
                    "My cheeks are red overall, so I often use a green-tone base", 25, 2, true),
            new SeedOption("RED_SPOT_DIRECT", "RED_SPOT_PARTIAL_VISIBLE",
                    "Noticeable redness on part of my cheeks or the tip of my nose", 50, 3, true),
            new SeedOption("RED_SPOT_DIRECT", "RED_SPOT_SLIGHT",
                    "A little faint redness in certain spots", 75, 4, true),
            new SeedOption("RED_SPOT_DIRECT", "RED_SPOT_EVEN_TONE",
                    "Almost no redness — my tone is even", 100, 5, true),

            // ── SENSITIVITY_DIRECT(Q13, 민감도) ──
            new SeedOption("SENSITIVITY_DIRECT", "SENSITIVITY_FREQUENT_REACTION",
                    "Most new products cause stinging, burning, redness, or breakouts", 0, 1, true),
            new SeedOption("SENSITIVITY_DIRECT", "SENSITIVITY_SPECIFIC_INGREDIENTS",
                    "I often react to specific ingredients like fragrance, alcohol, or strong acids", 25, 2, true),
            new SeedOption("SENSITIVITY_DIRECT", "SENSITIVITY_OCCASIONAL",
                    "Occasionally a particular product causes a reaction", 50, 3, true),
            new SeedOption("SENSITIVITY_DIRECT", "SENSITIVITY_STRONG_PRODUCTS_ONLY",
                    "Only very rarely, and only with harsh products such as high-strength retinol or peels", 75, 4, true),
            new SeedOption("SENSITIVITY_DIRECT", "SENSITIVITY_NO_REACTION",
                    "Almost everything works on me without irritation", 100, 5, true),

            // ── WRINKLE_DIRECT(Q14, 주름) ──
            new SeedOption("WRINKLE_DIRECT", "WRINKLE_DEEP_AT_REST",
                    "Deep lines stay clearly etched even when my face is relaxed", 0, 1, true),
            new SeedOption("WRINKLE_DIRECT", "WRINKLE_SHALLOW_AT_REST",
                    "Fine lines are visible even at rest", 25, 2, true),
            new SeedOption("WRINKLE_DIRECT", "WRINKLE_DEEP_ON_EXPRESSION",
                    "Lines crease deeply when I smile or frown, and linger a little afterward", 50, 3, true),
            new SeedOption("WRINKLE_DIRECT", "WRINKLE_SLIGHT_ON_EXPRESSION",
                    "Lines show only when I smile or frown, not otherwise", 75, 4, true),
            new SeedOption("WRINKLE_DIRECT", "WRINKLE_BARELY_VISIBLE",
                    "Barely any lines, whatever expression I make", 100, 5, true));

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        jdbcTemplate.update("""
                insert into survey_question (question_key, title, sort_order, active, tier) values
                    ('AVOIDANCE', 'Any of these apply to you?', 1, true, 'CORE'),
                    ('WATER_DIRECT', 'How would you describe your skin''s hydration?', 2, true, 'CORE'),
                    ('ROUGH_DIRECT', 'How would you describe your skin texture?', 3, true, 'CORE'),
                    ('PORES_DIRECT', 'How visible are your pores?', 4, true, 'CORE'),
                    ('WATER_SITUATIONAL', 'How does your skin feel 30 minutes after cleansing, before applying any products?', 5, true, 'CORE'),
                    ('ROUGH_SITUATIONAL', 'When you apply foundation or sunscreen, does it sit evenly, or does it lift in certain areas?', 6, true, 'CORE'),
                    ('PORES_SITUATIONAL', 'Looking in a mirror at arm''s length, where can you see your pores?', 7, true, 'CORE'),
                    ('SKIN_TYPE_CHECK', 'What''s your skin type?', 8, true, 'CORE'),
                    ('BLACKHEAD_DIRECT', 'How would you describe the blackheads on your face?', 9, true, 'PHOTO_SUBSTITUTE'),
                    ('MELANIN_DIRECT', 'How would you describe pigmentation on your face?', 10, true, 'PHOTO_SUBSTITUTE'),
                    ('ACNE_DIRECT', 'How would you describe your current acne?', 11, true, 'PHOTO_SUBSTITUTE'),
                    ('OILY_INTENSITY_DIRECT', 'After your normal skincare routine (or makeup), how soon does your skin start looking shiny or oily — especially in the T-zone?', 12, true, 'PHOTO_SUBSTITUTE'),
                    ('RED_SPOT_DIRECT', 'How would you describe redness on your face at rest?', 13, true, 'PHOTO_SUBSTITUTE'),
                    ('SENSITIVITY_DIRECT', 'How does your skin react to new products?', 14, true, 'PHOTO_SUBSTITUTE'),
                    ('WRINKLE_DIRECT', 'How would you describe your wrinkles at rest vs. in expression?', 15, true, 'PHOTO_SUBSTITUTE')
                on conflict (question_key) do nothing""");

        SEED_OPTIONS.forEach(o -> jdbcTemplate.update("""
                        insert into survey_option (question_key, code, label, value, sort_order, exclusive, active)
                        values (?, ?, ?, ?, ?, ?, true)
                        on conflict (question_key, code) do nothing""",
                o.questionKey(), o.code(), o.label(), o.value(), o.sortOrder(), o.exclusive()));
    }
}
