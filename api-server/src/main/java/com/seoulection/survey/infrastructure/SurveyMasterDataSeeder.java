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
                    "My skin is sensitive to alcohol-based skincare products, or I prefer to avoid them.",
                    null, 4, false),
            // 옛 AvoidanceFlag.NONE의 "단독 선택" 규칙이 이 컬럼으로 옮겨왔다.
            new SeedOption("AVOIDANCE", "NONE",
                    "None of the above.", null, 5, true),
            // NONE(해당 없음, 적극적 확인)과 다르다 — 이건 "밝히고 싶지 않다"는 비공개 의사다. 합치면
            // 안 되는 이유: 나중에 이 코드로 임신 위험 성분을 걸러내게 되면(hard_filter.py), 임신인데
            // 밝히기 싫어 응답 안 한 사람이 NONE과 똑같이 "임신 아님"으로 계산돼 위험 성분 제품을
            // 추천받을 수 있다. 익명 저장된 민감정보를 잘못 다뤄 되돌렸던 SEOUL-159/160과 같은 종류의 위험.
            new SeedOption("AVOIDANCE", "PREFER_NOT_TO_SAY",
                    "Prefer not to say / 응답하지 않음", null, 6, true),

            // ── WATER_DIRECT(Q1, 수분·직접) ──
            new SeedOption("WATER_DIRECT", "WATER_VERY_DRY",
                    "Very dry — often tight or flaky / 매우 건조 — 자주 당기고 각질이 있다", 0, 1, true),
            new SeedOption("WATER_DIRECT", "WATER_SOMEWHAT_DRY",
                    "Somewhat dry / 다소 건조한 편", 33, 2, true),
            new SeedOption("WATER_DIRECT", "WATER_BALANCED",
                    "Well balanced / 적당하다", 66, 3, true),
            new SeedOption("WATER_DIRECT", "WATER_WELL_HYDRATED",
                    "Well hydrated — rarely feels dry / 촉촉함 — 건조함을 거의 못 느낀다", 100, 4, true),

            // ── ROUGH_DIRECT(Q2, 거칠기·직접) ──
            new SeedOption("ROUGH_DIRECT", "ROUGH_BUMPY",
                    "Rough or bumpy / 거칠고 울퉁불퉁하다", 0, 1, true),
            new SeedOption("ROUGH_DIRECT", "ROUGH_UNEVEN",
                    "Uneven in some areas / 부분적으로 고르지 않다", 33, 2, true),
            new SeedOption("ROUGH_DIRECT", "ROUGH_MOSTLY_SMOOTH",
                    "Mostly smooth / 대체로 매끄럽다", 66, 3, true),
            new SeedOption("ROUGH_DIRECT", "ROUGH_VERY_SMOOTH",
                    "Very smooth / 매우 매끄럽다", 100, 4, true),

            // ── PORES_DIRECT(Q3, 모공·직접) ──
            new SeedOption("PORES_DIRECT", "PORES_VERY_VISIBLE",
                    "Very visible across my face / 얼굴 전반에 뚜렷하다", 0, 1, true),
            new SeedOption("PORES_DIRECT", "PORES_NOSE_AND_CHEEKS",
                    "Visible on my nose and cheeks / 코와 뺨에 보인다", 33, 2, true),
            new SeedOption("PORES_DIRECT", "PORES_SLIGHTLY_NOSE",
                    "Slightly visible on my nose / 코에 약간 보인다", 66, 3, true),
            new SeedOption("PORES_DIRECT", "PORES_BARELY_VISIBLE",
                    "Barely visible / 거의 안 보인다", 100, 4, true),

            // ── WATER_SITUATIONAL(Q4, 수분·상황) ──
            new SeedOption("WATER_SITUATIONAL", "WATER_SIT_TIGHT_STINGING",
                    "Very tight, sometimes stinging / 심하게 당기고 따가울 때도 있다", 0, 1, true),
            new SeedOption("WATER_SITUATIONAL", "WATER_SIT_SLIGHTLY_TIGHT",
                    "Slightly tight / 약간 당긴다", 33, 2, true),
            new SeedOption("WATER_SITUATIONAL", "WATER_SIT_COMFORTABLE",
                    "Comfortable / 편안하다", 66, 3, true),
            new SeedOption("WATER_SITUATIONAL", "WATER_SIT_SOFT_MOIST",
                    "Still soft and moist / 여전히 부드럽고 촉촉하다", 100, 4, true),

            // ── ROUGH_SITUATIONAL(Q5, 거칠기·메이크업) ──
            new SeedOption("ROUGH_SITUATIONAL", "ROUGH_SIT_LIFTS_SEVERAL_AREAS",
                    "Lifts or flakes across several areas — T-zone, cheeks, around the mouth / "
                            + "T존·볼·입가 등 여러 부위에서 들뜨거나 각질이 일어난다", 0, 1, true),
            new SeedOption("ROUGH_SITUATIONAL", "ROUGH_SIT_LIFTS_ONE_OR_TWO",
                    "Lifts in one or two spots — around the nose or mouth / "
                            + "코 주위나 입가 등 한두 부위에서 들뜬다", 33, 2, true),
            new SeedOption("ROUGH_SITUATIONAL", "ROUGH_SIT_MOSTLY_EVEN",
                    "Mostly even, slight lifting in dry spots / 대체로 고르지만 건조한 부위에서 살짝 들뜬다",
                    66, 3, true),
            new SeedOption("ROUGH_SITUATIONAL", "ROUGH_SIT_EVEN",
                    "Sits evenly everywhere / 어디든 고르게 자리 잡는다", 100, 4, true),

            // ── PORES_SITUATIONAL(Q6, 모공·상황) ──
            new SeedOption("PORES_SITUATIONAL", "PORES_SIT_MOST_OF_FACE",
                    "Most of my face / 얼굴 대부분", 0, 1, true),
            new SeedOption("PORES_SITUATIONAL", "PORES_SIT_NOSE_AND_CHEEKS",
                    "My nose and cheeks / 코와 뺨", 33, 2, true),
            new SeedOption("PORES_SITUATIONAL", "PORES_SIT_NOSE_ONLY",
                    "My nose only / 코 부분만", 66, 3, true),
            new SeedOption("PORES_SITUATIONAL", "PORES_SIT_BARELY_VISIBLE",
                    "Barely visible anywhere / 거의 안 보인다", 100, 4, true),

            // ── SKIN_TYPE_CHECK(Q7, 피부타입·검증용) — 점수가 아니라 피부타입 코드다. value 없음 ──
            new SeedOption("SKIN_TYPE_CHECK", "DRY",
                    "Dry / 건성", null, 1, true),
            new SeedOption("SKIN_TYPE_CHECK", "OILY",
                    "Oily / 지성", null, 2, true),
            new SeedOption("SKIN_TYPE_CHECK", "COMBINATION",
                    "Combination / 복합성", null, 3, true),
            new SeedOption("SKIN_TYPE_CHECK", "NORMAL",
                    "Normal / 중성", null, 4, true),
            new SeedOption("SKIN_TYPE_CHECK", "NOT_SURE",
                    "Not sure / 잘 모르겠어요", null, 5, true),

            // ══ 여기부터 PHOTO_SUBSTITUTE(Q8~Q14) — 사진 분석이 있으면 계산에서 안 쓰인다.
            //    "설문만" 경로(사진 없음)에서만 실제로 값이 된다. ══

            // ── BLACKHEAD_DIRECT(Q8, 블랙헤드) ──
            new SeedOption("BLACKHEAD_DIRECT", "BLACKHEAD_WIDESPREAD",
                    "코, 볼, 이마 등 얼굴 전반에 촘촘하게 퍼져 있다", 0, 1, true),
            new SeedOption("BLACKHEAD_DIRECT", "BLACKHEAD_NOSE_AND_BROW",
                    "코 전체와 미간까지 넓게 퍼져 있다", 25, 2, true),
            new SeedOption("BLACKHEAD_DIRECT", "BLACKHEAD_NOSE_ONLY",
                    "코 전체(콧볼 포함)에 있지만 다른 부위엔 거의 없다", 50, 3, true),
            new SeedOption("BLACKHEAD_DIRECT", "BLACKHEAD_FEW_ON_TIP",
                    "콧볼이나 코끝에 몇 개 정도만 작게 보인다", 75, 4, true),
            new SeedOption("BLACKHEAD_DIRECT", "BLACKHEAD_BARELY_VISIBLE",
                    "확대해서 봐도 거의 안 보인다", 100, 5, true),

            // ── MELANIN_DIRECT(Q9, 멜라닌·색소침착) ──
            new SeedOption("MELANIN_DIRECT", "MELANIN_SEVERE_PATCHY",
                    "동전 크기 이상의 진한 기미가 여러 개 있고, 얼굴 전체 톤이 얼룩덜룩하다", 0, 1, true),
            new SeedOption("MELANIN_DIRECT", "MELANIN_MANY_DARK_SPOTS",
                    "콩알만 한 잡티가 5개 이상 있고 뚜렷하게 진하다", 25, 2, true),
            new SeedOption("MELANIN_DIRECT", "MELANIN_SOME_DARK_SPOTS",
                    "잡티가 3~5개 정도 있고 색이 약간 진한 편이다", 50, 3, true),
            new SeedOption("MELANIN_DIRECT", "MELANIN_FEW_LIGHT_SPOTS",
                    "작은 잡티가 1~2개 정도 있고 색이 옅다", 75, 4, true),
            new SeedOption("MELANIN_DIRECT", "MELANIN_EVEN_TONE",
                    "잡티가 거의 없고 피부톤이 균일하다", 100, 5, true),

            // ── ACNE_DIRECT(Q10, 여드름) ──
            new SeedOption("ACNE_DIRECT", "ACNE_SEVERE_INFLAMED",
                    "염증성 여드름(붉고 아픈 것)이 5개 이상, 또는 뭉쳐서 덩어리진 부위가 있다", 0, 1, true),
            new SeedOption("ACNE_DIRECT", "ACNE_MODERATE",
                    "염증성 여드름이 2~4개 있다", 25, 2, true),
            new SeedOption("ACNE_DIRECT", "ACNE_MILD",
                    "염증성 여드름이 1개 정도 있다", 50, 3, true),
            new SeedOption("ACNE_DIRECT", "ACNE_WHITEHEADS_ONLY",
                    "염증은 없고 화이트헤드나 좁쌀 여드름만 몇 개 있다", 75, 4, true),
            new SeedOption("ACNE_DIRECT", "ACNE_CLEAR",
                    "여드름이 거의 없다", 100, 5, true),

            // ── OILY_INTENSITY_DIRECT(Q11, 유분/번들거림) ──
            new SeedOption("OILY_INTENSITY_DIRECT", "OILY_WITHIN_1H",
                    "1시간 이내에 T존이나 얼굴 전체가 번들거리기 시작한다", 0, 1, true),
            new SeedOption("OILY_INTENSITY_DIRECT", "OILY_BY_LUNCH",
                    "점심시간쯤(3~4시간 후) T존이 눈에 띄게 번들거린다", 25, 2, true),
            new SeedOption("OILY_INTENSITY_DIRECT", "OILY_LATE_AFTERNOON",
                    "오후 늦게(6시간 이상 후)나 되어야 살짝 번들거린다", 50, 3, true),
            new SeedOption("OILY_INTENSITY_DIRECT", "OILY_RARELY",
                    "하루가 끝날 때까지 거의 번들거리지 않는다", 75, 4, true),
            new SeedOption("OILY_INTENSITY_DIRECT", "OILY_DRY_INSTEAD",
                    "번들거림보다는 오히려 건조함이나 당김을 더 자주 느낀다", 100, 5, true),

            // ── RED_SPOT_DIRECT(Q12, 레드스팟·붉은기) ──
            new SeedOption("RED_SPOT_DIRECT", "RED_SPOT_VISIBLE_VESSELS",
                    "실핏줄이 보이거나 지속적인 붉은기가 있어 화장으로도 잘 안 가려진다", 0, 1, true),
            new SeedOption("RED_SPOT_DIRECT", "RED_SPOT_OVERALL_CHEEKS",
                    "볼 전체가 붉은 편이라 그린 톤 베이스를 자주 쓴다", 25, 2, true),
            new SeedOption("RED_SPOT_DIRECT", "RED_SPOT_PARTIAL_VISIBLE",
                    "볼 일부나 코끝에 붉은기가 눈에 띄게 있다", 50, 3, true),
            new SeedOption("RED_SPOT_DIRECT", "RED_SPOT_SLIGHT",
                    "특정 부위에 옅은 붉은기가 살짝 있다", 75, 4, true),
            new SeedOption("RED_SPOT_DIRECT", "RED_SPOT_EVEN_TONE",
                    "붉은기가 거의 없고 피부색이 균일하다", 100, 5, true),

            // ── SENSITIVITY_DIRECT(Q13, 민감도) ──
            new SeedOption("SENSITIVITY_DIRECT", "SENSITIVITY_FREQUENT_REACTION",
                    "대부분의 새 제품에서 따가움·화끈거림·붉어짐·트러블 중 하나 이상이 자주 나타난다", 0, 1, true),
            new SeedOption("SENSITIVITY_DIRECT", "SENSITIVITY_SPECIFIC_INGREDIENTS",
                    "향료, 알코올, 고농도 산 등 특정 성분에서 자주 반응한다", 25, 2, true),
            new SeedOption("SENSITIVITY_DIRECT", "SENSITIVITY_OCCASIONAL",
                    "가끔 특정 제품에서 반응이 있다", 50, 3, true),
            new SeedOption("SENSITIVITY_DIRECT", "SENSITIVITY_STRONG_PRODUCTS_ONLY",
                    "자극이 강한 제품(고농도 레티놀, 필링 등)에서만 아주 가끔 살짝 반응한다", 75, 4, true),
            new SeedOption("SENSITIVITY_DIRECT", "SENSITIVITY_NO_REACTION",
                    "거의 모든 제품에 자극 없이 잘 맞는다", 100, 5, true),

            // ── WRINKLE_DIRECT(Q14, 주름) ──
            new SeedOption("WRINKLE_DIRECT", "WRINKLE_DEEP_AT_REST",
                    "표정을 풀어도 깊게 새겨진 주름이 뚜렷하게 남아 있다", 0, 1, true),
            new SeedOption("WRINKLE_DIRECT", "WRINKLE_SHALLOW_AT_REST",
                    "편안한 상태에서도 얕은 주름이 보인다", 25, 2, true),
            new SeedOption("WRINKLE_DIRECT", "WRINKLE_DEEP_ON_EXPRESSION",
                    "웃거나 찡그릴 때 주름이 깊게 잡히고, 풀어도 살짝 남는다", 50, 3, true),
            new SeedOption("WRINKLE_DIRECT", "WRINKLE_SLIGHT_ON_EXPRESSION",
                    "웃거나 찡그릴 때만 주름이 살짝 보이고 평소엔 안 보인다", 75, 4, true),
            new SeedOption("WRINKLE_DIRECT", "WRINKLE_BARELY_VISIBLE",
                    "어떤 표정을 지어도 주름이 거의 안 보인다", 100, 5, true));

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        jdbcTemplate.update("""
                insert into survey_question (question_key, title, sort_order, active, tier) values
                    ('AVOIDANCE', 'Any of these apply to you?', 1, true, 'CORE'),
                    ('WATER_DIRECT', 'How would you describe your skin''s hydration? / 피부 수분 상태는 어떤가요?', 2, true, 'CORE'),
                    ('ROUGH_DIRECT', 'How would you describe your skin texture? / 피부결은 어떤가요?', 3, true, 'CORE'),
                    ('PORES_DIRECT', 'How visible are your pores? / 모공은 얼마나 눈에 띄나요?', 4, true, 'CORE'),
                    ('WATER_SITUATIONAL', 'How does your skin feel 30 minutes after cleansing, before applying any products? / '
                        || '세안 후 아무것도 바르지 않은 상태로 30분이 지나면 피부가 어떤가요?', 5, true, 'CORE'),
                    ('ROUGH_SITUATIONAL', 'When you apply foundation or sunscreen, does it sit evenly, or does it lift in certain areas? / '
                        || '파운데이션이나 선크림을 바를 때, 피부에 고르게 자리 잡나요 아니면 특정 부위에서 들뜨나요?', 6, true, 'CORE'),
                    ('PORES_SITUATIONAL', 'Looking in a mirror at arm''s length, where can you see your pores? / '
                        || '팔 길이만큼 떨어져서 거울을 봤을 때, 모공이 보이는 부위는?', 7, true, 'CORE'),
                    ('SKIN_TYPE_CHECK', 'What''s your skin type? / 피부 타입은 무엇인가요?', 8, true, 'CORE'),
                    ('BLACKHEAD_DIRECT', 'How would you describe the blackheads on your face? / '
                        || '코, 볼, 이마 등을 밝은 조명 아래 자세히 봤을 때, 블랙헤드는 어떤 모습인가요?', 9, true, 'PHOTO_SUBSTITUTE'),
                    ('MELANIN_DIRECT', 'How would you describe pigmentation on your face? / '
                        || '얼굴에 있는 기미·잡티의 크기, 개수, 진한 정도는 어떤가요?', 10, true, 'PHOTO_SUBSTITUTE'),
                    ('ACNE_DIRECT', 'How would you describe your current acne? / '
                        || '현재 얼굴에 있는 여드름의 종류와 개수는 어떤가요?', 11, true, 'PHOTO_SUBSTITUTE'),
                    ('OILY_INTENSITY_DIRECT', 'After your normal skincare routine (or makeup), how soon does your skin '
                        || 'start looking shiny/oily — especially in the T-zone? / '
                        || '평소 스킨케어(또는 메이크업)를 마친 후, 얼굴에 기름기나 번들거림이 나타나기까지 보통 얼마나 걸리나요?',
                        12, true, 'PHOTO_SUBSTITUTE'),
                    ('RED_SPOT_DIRECT', 'How would you describe redness on your face at rest? / '
                        || '특별한 자극이 없는 평상시에도 얼굴에 붉은기가 있나요?', 13, true, 'PHOTO_SUBSTITUTE'),
                    ('SENSITIVITY_DIRECT', 'How does your skin react to new products? / '
                        || '새로운 화장품이나 각질 제거 제품, 마스크팩을 사용했을 때 피부는 보통 어떻게 반응하나요?',
                        14, true, 'PHOTO_SUBSTITUTE'),
                    ('WRINKLE_DIRECT', 'How would you describe your wrinkles at rest vs. in expression? / '
                        || '표정을 짓지 않고 편안하게 있을 때와 웃거나 찡그릴 때, 주름은 어떤가요?', 15, true, 'PHOTO_SUBSTITUTE')
                on conflict (question_key) do nothing""");

        SEED_OPTIONS.forEach(o -> jdbcTemplate.update("""
                        insert into survey_option (question_key, code, label, value, sort_order, exclusive, active)
                        values (?, ?, ?, ?, ?, ?, true)
                        on conflict (question_key, code) do nothing""",
                o.questionKey(), o.code(), o.label(), o.value(), o.sortOrder(), o.exclusive()));
    }
}
