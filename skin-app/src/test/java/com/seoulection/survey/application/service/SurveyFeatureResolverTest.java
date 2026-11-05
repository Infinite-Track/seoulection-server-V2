package com.seoulection.survey.application.service;

import com.seoulection.skin.domain.entity.SkinScorePolicy;
import com.seoulection.skin.application.port.out.SkinScorePolicyRepository;
import com.seoulection.skin.domain.vo.CategoryScore;
import com.seoulection.survey.application.dto.command.SubmitSurveyCommand;
import com.seoulection.survey.application.dto.result.SurveyDerivedInput;
import com.seoulection.survey.domain.entity.SurveyAnswer;
import com.seoulection.survey.domain.entity.SurveyOption;
import com.seoulection.survey.domain.entity.SurveyQuestion;
import com.seoulection.survey.domain.entity.SurveyQuestionRole;
import com.seoulection.survey.domain.entity.SurveyQuestionTier;
import com.seoulection.survey.application.port.out.SurveyAnswerRepository;
import com.seoulection.survey.application.port.out.SurveyOptionRepository;
import com.seoulection.survey.application.port.out.SkinTypeRuleRepository;
import com.seoulection.survey.application.port.out.SurveyQuestionRepository;
import com.seoulection.survey.domain.entity.SkinTypeRule;
import com.seoulection.survey.domain.vo.SurveyOptionCatalog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.lenient;

/**
 * 설문 답 → 추천 계산 입력 변환 규칙 검증.
 *
 * <p>어느 문항이 어느 지표에 몇 %로 들어가는지는 데이터(문항 마스터)라서, 테스트도 매핑을 mock으로 준다.
 * 기본 매핑은 V11 마이그레이션이 옮긴 것과 같다(두 문항짜리 지표 50/50, 한 문항짜리 100). 어드민이 옵션 점수나
 * 매핑을 바꾸면 다음 호출부터 바로 반영돼야 하므로(캐시 없음), 매 테스트가 저장소를 새로 찌르는지도 간접 확인한다.
 */
@ExtendWith(MockitoExtension.class)
class SurveyFeatureResolverTest {

    @Mock
    SurveyAnswerRepository surveyAnswerRepository;

    @Mock
    SurveyOptionRepository surveyOptionRepository;

    @Mock
    SurveyQuestionRepository surveyQuestionRepository;

    @Mock
    SkinScorePolicyRepository skinScorePolicyRepository;

    @Mock
    SkinTypeRuleRepository skinTypeRuleRepository;

    @InjectMocks
    SurveyFeatureResolver resolver;

    private final Map<String, SurveyOptionCatalog> catalogs = new HashMap<>();

    // ── 기본 매핑(V11과 동일) ──────────────────────────────────────────────────────────────
    private static SurveyQuestion core(String key, String featureKey, int weight) {
        return new SurveyQuestion(key, key, 1, true, SurveyQuestionTier.CORE, featureKey, weight, SurveyQuestionRole.SCORE);
    }

    private static SurveyQuestion flag(String key) {
        return new SurveyQuestion(key, key, 1, true, SurveyQuestionTier.CORE);
    }

    private static final List<SurveyQuestion> DEFAULT_QUESTIONS = List.of(
            flag("AVOIDANCE"),
            core("WATER_DIRECT", "water_score", 50), core("WATER_SITUATIONAL", "water_score", 50),
            core("ROUGH_DIRECT", "rough_score", 50), core("ROUGH_SITUATIONAL", "rough_score", 50),
            core("OILY_INTENSITY_DIRECT", "oily_intensity_score", 50), core("OILY_INTENSITY_SITUATIONAL", "oily_intensity_score", 50),
            core("SENSITIVITY_DIRECT", "sensitivity_score", 50), core("SENSITIVITY_SITUATIONAL", "sensitivity_score", 50),
            flag("SKIN_TYPE_CHECK"), flag("AVOID_INGREDIENT"),
            core("PORES_DIRECT", "pores_score", 100), core("BLACKHEAD_DIRECT", "blackhead_score", 100),
            core("MELANIN_DIRECT", "melanin_score", 100), core("ACNE_DIRECT", "acne_score", 100),
            core("RED_SPOT_DIRECT", "red_spot_score", 100), core("WRINKLE_DIRECT", "wrinkle_score", 100)
    );

    private static SkinScorePolicy policy(String featureKey, String label, double minAnsweredWeight) {
        return new SkinScorePolicy(featureKey, label, 1.0, 0.0, 0.7, 0.33, 1.0, "skin-score-v1", minAnsweredWeight);
    }

    private static final List<SkinScorePolicy> DEFAULT_POLICIES = Stream.of(
            new String[]{"water_score", "Hydration"}, new String[]{"rough_score", "Texture"},
            new String[]{"oily_intensity_score", "Oiliness"}, new String[]{"sensitivity_score", "Sensitivity"},
            new String[]{"pores_score", "Pores"}, new String[]{"blackhead_score", "Blackheads"},
            new String[]{"melanin_score", "Pigmentation"}, new String[]{"acne_score", "Acne"},
            new String[]{"red_spot_score", "Redness"}, new String[]{"wrinkle_score", "Wrinkles"}
    ).map(p -> policy(p[0], p[1], 0.5)).toList();

    @BeforeEach
    void defaultMapping() {
        catalogs.clear();
        // 매핑·정책은 대부분의 테스트가 쓰지만 전부는 아니다(예: 제출 거부 테스트) → lenient.
        lenient().when(surveyQuestionRepository.findAllOrdered()).thenReturn(DEFAULT_QUESTIONS);
        lenient().when(skinScorePolicyRepository.findAll()).thenReturn(DEFAULT_POLICIES);
        // 규칙 행이 없으면 V17 초깃값 — T존·볼 문항은 _V24 키라 옛 문항만 쓰는 테스트에는 영향이 없다.
        lenient().when(skinTypeRuleRepository.find()).thenReturn(Optional.empty());
        lenient().when(surveyOptionRepository.findCatalogs(anyCollection())).thenAnswer(invocation -> {
            Collection<String> questionKeys = invocation.getArgument(0);
            Map<String, SurveyOptionCatalog> selected = new LinkedHashMap<>();
            questionKeys.forEach(questionKey -> selected.put(
                    questionKey,
                    catalogs.getOrDefault(questionKey, SurveyOptionCatalog.of(questionKey, List.of()))));
            return selected;
        });
    }

    private static SurveyOption option(String questionKey, String code, Integer value) {
        return new SurveyOption(1L, questionKey, code, code, value, 1, true, true);
    }

    private static SurveyAnswer answer(String questionKey, String code) {
        return new SurveyAnswer(questionKey, List.of(code), Instant.parse("2026-07-17T00:00:00Z"));
    }

    private void catalog(String questionKey, SurveyOption... options) {
        catalogs.put(questionKey, SurveyOptionCatalog.of(questionKey, List.of(options)));
    }

    // ── 전부터 있던 규칙 ──────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("AVOIDANCE 답은 코드 그대로 avoidances로 나간다")
    void resolve_extractsAvoidanceCodes() {
        given(surveyAnswerRepository.findByUserId(7L)).willReturn(List.of(
                new SurveyAnswer("AVOIDANCE", List.of("PREGNANT", "FRAGRANCE_ALLERGY"),
                        Instant.parse("2026-07-17T00:00:00Z"))
        ));

        SurveyDerivedInput result = resolver.resolve(7L);

        assertThat(result.avoidances()).containsExactly("PREGNANT", "FRAGRANCE_ALLERGY");
        assertThat(result.categoryScores()).isEmpty();
    }

    @Test
    @DisplayName("건강 정보에 동의하지 않은 비회원(avoidances 없음)도 기피 성분 문항의 그룹·이름은 그대로 나간다")
    void resolveFromSubmission_keepsAvoidIngredientsWithoutHealthAnswers() {
        catalog("AVOIDANCE", option("AVOIDANCE", "PREGNANT", null));
        catalog("AVOID_INGREDIENT",
                new SurveyOption(1L, "AVOID_INGREDIENT", "FRAGRANCE", "Fragrance", null, 1, false, true),
                new SurveyOption(2L, "AVOID_INGREDIENT", "DRYING_ALCOHOL", "Drying alcohol", null, 3, false, true));

        SurveyDerivedInput result = resolver.resolveFromSubmission(
                List.of(),
                List.of(
                        new SubmitSurveyCommand.AnswerInput("AVOID_INGREDIENT", List.of("DRYING_ALCOHOL", "FRAGRANCE")),
                        // 이름으로 고른 성분은 선택지 마스터가 없다 — 카탈로그를 찾지 않고 이름 규칙으로 정규화한다.
                        new SubmitSurveyCommand.AnswerInput("AVOID_INGREDIENT_NAME", List.of(" Niacinamide ", "niacinamide"))
                )
        );

        assertThat(result.avoidances()).isEmpty();
        assertThat(result.avoidIngredientGroups()).containsExactly("FRAGRANCE", "DRYING_ALCOHOL");
        assertThat(result.avoidIngredientNames()).containsExactly("niacinamide");
        then(surveyOptionRepository).should().findCatalogs(argThat(
                keys -> !keys.contains("AVOID_INGREDIENT_NAME")));
    }

    @Test
    @DisplayName("직접·상황형 두 문항(50/50)을 다 답했으면 옵션 점수를 평균해 0~1 스케일로 만든다")
    void resolve_averagesDirectAndSituationalAnswers() {
        given(surveyAnswerRepository.findByUserId(7L)).willReturn(List.of(
                answer("WATER_DIRECT", "WATER_VERY_DRY"),
                answer("WATER_SITUATIONAL", "WATER_SIT_COMFORTABLE")
        ));
        catalog("WATER_DIRECT", option("WATER_DIRECT", "WATER_VERY_DRY", 0));
        catalog("WATER_SITUATIONAL", option("WATER_SITUATIONAL", "WATER_SIT_COMFORTABLE", 66));

        SurveyDerivedInput result = resolver.resolve(7L);

        assertThat(result.categoryScores()).containsExactly(
                new CategoryScore("water_score", 33.0 / 100.0)
        );
    }

    @Test
    @DisplayName("한쪽만 답했으면 그 값 하나만 쓴다(답한 비중 50% = 기본 최소 비중 0.5 충족)")
    void resolve_usesSingleAnswerWhenOnlyOneQuestionAnswered() {
        given(surveyAnswerRepository.findByUserId(7L)).willReturn(List.of(
                answer("ROUGH_DIRECT", "ROUGH_VERY_SMOOTH")
        ));
        catalog("ROUGH_DIRECT", option("ROUGH_DIRECT", "ROUGH_VERY_SMOOTH", 100));

        SurveyDerivedInput result = resolver.resolve(7L);

        assertThat(result.categoryScores()).containsExactly(
                new CategoryScore("rough_score", 1.0)
        );
    }

    @Test
    @DisplayName("한 번도 제출한 적 없는 사용자는 avoidances·categoryScores 둘 다 빈 목록 " +
            "(문항에 답이 없으니 선택지 카탈로그도 조회하지 않는다)")
    void resolve_neverSubmitted_returnsEmpty() {
        given(surveyAnswerRepository.findByUserId(999L)).willReturn(List.of());

        SurveyDerivedInput result = resolver.resolve(999L);

        assertThat(result.avoidances()).isEmpty();
        assertThat(result.categoryScores()).isEmpty();
        then(surveyOptionRepository).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("답이 하나도 없는 지표는 만들지 않는다")
    void resolve_omitsFeaturesWithNoAnswerAtAll() {
        given(surveyAnswerRepository.findByUserId(7L)).willReturn(List.of(
                answer("PORES_DIRECT", "PORES_BARELY_VISIBLE")
        ));
        catalog("PORES_DIRECT", option("PORES_DIRECT", "PORES_BARELY_VISIBLE", 100));

        SurveyDerivedInput result = resolver.resolve(7L);

        assertThat(result.categoryScores()).containsExactly(
                new CategoryScore("pores_score", 1.0)
        );
        assertThat(result.isConsistent("pores_score")).isTrue();
    }

    @Test
    @DisplayName("유분 직접형·상황형 답변은 유효한 선택지 점수의 평균으로 계산하고 한 칸 차이는 일관으로 본다")
    void resolve_averagesOilDirectAndSituationalAnswers() {
        given(surveyAnswerRepository.findByUserId(7L)).willReturn(List.of(
                answer("OILY_INTENSITY_DIRECT", "OILY_T_ZONE"),
                answer("OILY_INTENSITY_SITUATIONAL", "OILY_SIT_END_OF_DAY")
        ));
        catalog("OILY_INTENSITY_DIRECT", option("OILY_INTENSITY_DIRECT", "OILY_T_ZONE", 33));
        catalog("OILY_INTENSITY_SITUATIONAL", option("OILY_INTENSITY_SITUATIONAL", "OILY_SIT_END_OF_DAY", 66));

        SurveyDerivedInput result = resolver.resolve(7L);

        assertThat(result.categoryScores()).containsExactly(
                new CategoryScore("oily_intensity_score", 49.5 / 100.0)
        );
        assertThat(result.isConsistent("oily_intensity_score")).isTrue();
    }

    @Test
    @DisplayName("비회원 경로 — 저장 없이 이번 요청에 실려온 답만으로 검증·변환한다")
    void resolveFromSubmission_validatesAndResolvesWithoutPersisting() {
        catalog("AVOIDANCE", option("AVOIDANCE", "PREGNANT", null));
        catalog("ACNE_DIRECT", option("ACNE_DIRECT", "ACNE_CLEAR", 100));
        catalog("SKIN_TYPE_CHECK", option("SKIN_TYPE_CHECK", "DRY", null));

        SurveyDerivedInput result = resolver.resolveFromSubmission(
                List.of("PREGNANT"),
                List.of(
                        new SubmitSurveyCommand.AnswerInput("ACNE_DIRECT", List.of("ACNE_CLEAR")),
                        new SubmitSurveyCommand.AnswerInput("SKIN_TYPE_CHECK", List.of("DRY"))
                )
        );

        assertThat(result.avoidances()).containsExactly("PREGNANT");
        assertThat(result.categoryScores()).containsExactly(new CategoryScore("acne_score", 1.0));
        assertThat(result.skinTypeCode()).isEqualTo("dry");
        then(surveyAnswerRepository).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("비회원 경로 — AVOIDANCE는 answers가 아니라 avoidances로만 받는다")
    void resolveFromSubmission_rejectsAvoidanceInsideAnswers() {
        assertThatThrownBy(() -> resolver.resolveFromSubmission(
                List.of(),
                List.of(new SubmitSurveyCommand.AnswerInput("AVOIDANCE", List.of("NONE")))
        )).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("비회원 경로 — 모르는 코드는 카탈로그 검증에서 거부된다")
    void resolveFromSubmission_rejectsUnknownCode() {
        catalog("AVOIDANCE", option("AVOIDANCE", "PREGNANT", null));

        assertThatThrownBy(() -> resolver.resolveFromSubmission(List.of("NOT_A_REAL_CODE"), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ── V11: 매핑이 데이터가 되면서 생긴 규칙 ───────────────────────────────────────────────

    @Test
    @DisplayName("관리자가 만든 새 문항이 지표에 묶여 있으면 코드 수정 없이 점수에 들어간다 — 비중대로 가중 평균")
    void resolve_weightsAnswersByAdminConfiguredWeight() {
        given(surveyQuestionRepository.findAllOrdered()).willReturn(List.of(
                core("OILY_TZONE", "oily_intensity_score", 70),
                core("OILY_UZONE", "oily_intensity_score", 30)
        ));
        given(surveyAnswerRepository.findByUserId(7L)).willReturn(List.of(
                answer("OILY_TZONE", "T0"), answer("OILY_UZONE", "U100")
        ));
        catalog("OILY_TZONE", option("OILY_TZONE", "T0", 0));
        catalog("OILY_UZONE", option("OILY_UZONE", "U100", 100));

        SurveyDerivedInput result = resolver.resolve(7L);

        // (0×70 + 100×30) / 100 = 30
        assertThat(result.categoryScores()).hasSize(1);
        assertThat(result.categoryScores().get(0).key()).isEqualTo("oily_intensity_score");
        assertThat(result.categoryScores().get(0).score()).isCloseTo(0.30, within(1e-9));
        assertThat(result.categoryScores().get(0).key()).isEqualTo("oily_intensity_score");
    }

    @Test
    @DisplayName("지표가 지정되지 않은(새로 만들었지만 아직 매핑 안 한) 문항의 답은 오류 없이 무시된다")
    void resolve_ignoresAnswersToQuestionsWithoutFeature() {
        given(surveyQuestionRepository.findAllOrdered()).willReturn(List.of(
                flag("NEW_UNMAPPED_QUESTION"),
                core("ACNE_DIRECT", "acne_score", 100)
        ));
        given(surveyAnswerRepository.findByUserId(7L)).willReturn(List.of(
                answer("NEW_UNMAPPED_QUESTION", "ANY"),
                answer("ACNE_DIRECT", "ACNE_CLEAR"),
                // 문항 마스터에 아예 없는 키(삭제됐거나 옛 응답)도 조용히 지나간다.
                answer("DELETED_QUESTION", "X")
        ));
        catalog("ACNE_DIRECT", option("ACNE_DIRECT", "ACNE_CLEAR", 100));

        SurveyDerivedInput result = resolver.resolve(7L);

        assertThat(result.categoryScores()).containsExactly(new CategoryScore("acne_score", 1.0));
        then(surveyOptionRepository).should().findCatalogs(argThat(
                keys -> !keys.contains("NEW_UNMAPPED_QUESTION") && !keys.contains("DELETED_QUESTION")));
    }

    @Test
    @DisplayName("답한 비중이 정책의 최소 비중에 못 미치면 그 지표는 만들지 않는다 (민감 5문항 중 3개만 답함, 최소 0.8)")
    void resolve_dropsFeatureBelowMinAnsweredWeight() {
        given(surveyQuestionRepository.findAllOrdered()).willReturn(List.of(
                core("SENS_STING", "sensitivity_score", 20), core("SENS_BURN", "sensitivity_score", 20),
                core("SENS_ITCH", "sensitivity_score", 20), core("SENS_TIGHT", "sensitivity_score", 20),
                core("SENS_RED", "sensitivity_score", 20)
        ));
        given(skinScorePolicyRepository.findAll()).willReturn(List.of(policy("sensitivity_score", "Sensitivity", 0.8)));
        given(surveyAnswerRepository.findByUserId(7L)).willReturn(List.of(
                answer("SENS_STING", "A"), answer("SENS_BURN", "A"), answer("SENS_ITCH", "A"),
                answer("SENS_TIGHT", "NOT_SURE") // value null → 답하지 않은 것으로 센다
        ));
        catalog("SENS_STING", option("SENS_STING", "A", 50));
        catalog("SENS_BURN", option("SENS_BURN", "A", 50));
        catalog("SENS_ITCH", option("SENS_ITCH", "A", 50));
        catalog("SENS_TIGHT", option("SENS_TIGHT", "NOT_SURE", null));

        SurveyDerivedInput result = resolver.resolve(7L);

        assertThat(result.categoryScores()).isEmpty();
    }

    @Test
    @DisplayName("최소 비중을 넘기면 답한 문항만으로 정규화해 계산한다 (5문항 중 4개, 최소 0.8)")
    void resolve_normalizesByAnsweredWeightWhenAboveMinimum() {
        given(surveyQuestionRepository.findAllOrdered()).willReturn(List.of(
                core("SENS_STING", "sensitivity_score", 20), core("SENS_BURN", "sensitivity_score", 20),
                core("SENS_ITCH", "sensitivity_score", 20), core("SENS_TIGHT", "sensitivity_score", 20),
                core("SENS_RED", "sensitivity_score", 20)
        ));
        given(skinScorePolicyRepository.findAll()).willReturn(List.of(policy("sensitivity_score", "Sensitivity", 0.8)));
        given(surveyAnswerRepository.findByUserId(7L)).willReturn(List.of(
                answer("SENS_STING", "A"), answer("SENS_BURN", "A"), answer("SENS_ITCH", "A"), answer("SENS_TIGHT", "B")
        ));
        catalog("SENS_STING", option("SENS_STING", "A", 100));
        catalog("SENS_BURN", option("SENS_BURN", "A", 100));
        catalog("SENS_ITCH", option("SENS_ITCH", "A", 100));
        catalog("SENS_TIGHT", option("SENS_TIGHT", "B", 0));

        SurveyDerivedInput result = resolver.resolve(7L);

        // (100+100+100+0)×20 / 80 = 75
        assertThat(result.categoryScores()).hasSize(1);
        assertThat(result.categoryScores().get(0).score()).isCloseTo(0.75, within(1e-9));
        // 다섯 중 하나가 비어 전체 비중을 못 채웠으므로 "일관" 판정은 하지 않는다.
        assertThat(result.isConsistent("sensitivity_score")).isFalse();
    }

    @Test
    @DisplayName("상한이 걸린 선택지(결절 '예')를 고르면 지표 점수가 그 값으로 눌리고 진료 안내가 켜진다")
    void resolve_capsFeatureScoreAndFlagsReferral() {
        given(surveyQuestionRepository.findAllOrdered()).willReturn(List.of(
                core("ACNE_DIRECT", "acne_score", 100),
                new SurveyQuestion("ACNE_NODULE", "nodule", 2, true, SurveyQuestionTier.PHOTO_SUBSTITUTE,
                        "acne_score", 0, SurveyQuestionRole.FLAG)
        ));
        given(surveyAnswerRepository.findByUserId(7L)).willReturn(List.of(
                answer("ACNE_DIRECT", "ACNE_CLEAR"), answer("ACNE_NODULE", "YES")
        ));
        catalog("ACNE_DIRECT", option("ACNE_DIRECT", "ACNE_CLEAR", 100));
        catalog("ACNE_NODULE",
                new SurveyOption(9L, "ACNE_NODULE", "YES", "Yes", null, 1, true, true, 25, true),
                new SurveyOption(10L, "ACNE_NODULE", "NO", "No", null, 2, true, true, null, false));

        SurveyDerivedInput result = resolver.resolve(7L);

        assertThat(result.categoryScores()).containsExactly(new CategoryScore("acne_score", 0.25));
        assertThat(result.dermatologistReferral()).isTrue();
    }

    @Test
    @DisplayName("MODIFIER 문항의 답은 점수 산식에 들어가지 않고 modifiers로만 나간다")
    void resolve_keepsModifierOutOfScore() {
        given(surveyQuestionRepository.findAllOrdered()).willReturn(List.of(
                core("OILY_TZONE", "oily_intensity_score", 50), core("OILY_UZONE", "oily_intensity_score", 50),
                new SurveyQuestion("OILY_RETURN", "return", 3, true, SurveyQuestionTier.CORE,
                        "oily_intensity_score", 100, SurveyQuestionRole.MODIFIER)
        ));
        given(surveyAnswerRepository.findByUserId(7L)).willReturn(List.of(
                answer("OILY_TZONE", "A"), answer("OILY_UZONE", "A"), answer("OILY_RETURN", "FAST")
        ));
        catalog("OILY_TZONE", option("OILY_TZONE", "A", 100));
        catalog("OILY_UZONE", option("OILY_UZONE", "A", 100));
        catalog("OILY_RETURN", option("OILY_RETURN", "FAST", 0));

        SurveyDerivedInput result = resolver.resolve(7L);

        // 산식은 CORE 둘만: 100. MODIFIER 값 0은 점수를 끌어내리지 않는다.
        assertThat(result.categoryScores()).containsExactly(new CategoryScore("oily_intensity_score", 1.0));
        assertThat(result.modifiers()).isEqualTo(Map.of("OILY_RETURN", 0.0));
        assertThat(result.dermatologistReferral()).isFalse();
    }

    @Test
    @DisplayName("설문 개편 뒤 새 문항에 답한 사용자 — 비활성(옛) 문항의 답은 섞지 않는다")
    void resolve_prefersActiveAnswersOverLegacy() {
        given(surveyQuestionRepository.findAllOrdered()).willReturn(List.of(
                core("WATER_DIRECT", "water_score", 50),
                new SurveyQuestion("WATER_OLD", "old", 2, false, SurveyQuestionTier.CORE,
                        "water_score", 50, SurveyQuestionRole.SCORE)
        ));
        given(surveyAnswerRepository.findByUserId(7L)).willReturn(List.of(
                answer("WATER_DIRECT", "A"), answer("WATER_OLD", "B")
        ));
        catalog("WATER_DIRECT", option("WATER_DIRECT", "A", 100));
        catalog("WATER_OLD", option("WATER_OLD", "B", 0));

        SurveyDerivedInput result = resolver.resolve(7L);

        // 옛 답 0이 섞였다면 50이 됐을 것. 활성 문항만으로 100.
        assertThat(result.categoryScores()).containsExactly(new CategoryScore("water_score", 1.0));
        assertThat(result.isConsistent("water_score")).isTrue();
    }

    @Test
    @DisplayName("설문 개편 뒤 아직 새 설문을 안 한 사용자 — 비활성(옛) 문항의 답으로 계속 추천받는다")
    void resolve_fallsBackToLegacyAnswersWhenNoActiveAnswer() {
        given(surveyQuestionRepository.findAllOrdered()).willReturn(List.of(
                core("ACNE_INFLAMED", "acne_score", 100),
                new SurveyQuestion("ACNE_DIRECT", "old", 2, false, SurveyQuestionTier.PHOTO_SUBSTITUTE,
                        "acne_score", 100, SurveyQuestionRole.SCORE)
        ));
        given(surveyAnswerRepository.findByUserId(7L)).willReturn(List.of(answer("ACNE_DIRECT", "ACNE_MILD")));
        // 옛 선택지가 비활성이어도 코드로 찾는다.
        catalog("ACNE_DIRECT", new SurveyOption(1L, "ACNE_DIRECT", "ACNE_MILD", "Mild", 67, 1, true, false));

        SurveyDerivedInput result = resolver.resolve(7L);

        assertThat(result.categoryScores()).containsExactly(new CategoryScore("acne_score", 0.67));
    }

    @Test
    @DisplayName("활성 문항에 답했지만 최소 비중 미달이면 옛 답으로 메우지 않는다(지표 없음)")
    void resolve_doesNotPatchActiveShortfallWithLegacy() {
        given(surveyQuestionRepository.findAllOrdered()).willReturn(List.of(
                core("S1", "sensitivity_score", 50), core("S2", "sensitivity_score", 50),
                new SurveyQuestion("SENSITIVITY_DIRECT", "old", 3, false, SurveyQuestionTier.CORE,
                        "sensitivity_score", 100, SurveyQuestionRole.SCORE)
        ));
        given(skinScorePolicyRepository.findAll()).willReturn(List.of(policy("sensitivity_score", "Sensitivity", 1.0)));
        given(surveyAnswerRepository.findByUserId(7L)).willReturn(List.of(
                answer("S1", "A"), answer("SENSITIVITY_DIRECT", "B")
        ));
        catalog("S1", option("S1", "A", 100));
        catalog("SENSITIVITY_DIRECT", option("SENSITIVITY_DIRECT", "B", 0));

        SurveyDerivedInput result = resolver.resolve(7L);

        assertThat(result.categoryScores()).isEmpty();
    }

    // ── V2.4(V16) 이식 ────────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("SKIN_TYPE_CHECK 의 '잘 모르겠다'(NOT_SURE)는 피부타입 null 이다 — not_sure 가 추천 서버로 가지 않는다")
    void resolveFromSubmission_notSureSkinTypeIsNull() {
        catalog("AVOIDANCE");
        catalog("SKIN_TYPE_CHECK", option("SKIN_TYPE_CHECK", "NOT_SURE", null));

        SurveyDerivedInput result = resolver.resolveFromSubmission(List.of(),
                List.of(new SubmitSurveyCommand.AnswerInput("SKIN_TYPE_CHECK", List.of("NOT_SURE"))));

        assertThat(result.skinTypeCode()).isNull();
    }

    @Test
    @DisplayName("두 문항짜리 지표에서 한 문항만 답하면 점수는 나오지만 '일관'으로 표시하지 않는다(어긋남을 확인할 수 없다)")
    void resolve_partialAnswerIsNotConsistent() {
        given(surveyAnswerRepository.findByUserId(7L)).willReturn(List.of(
                answer("WATER_DIRECT", "WATER_BALANCED")
        ));
        catalog("WATER_DIRECT", option("WATER_DIRECT", "WATER_BALANCED", 66));

        SurveyDerivedInput result = resolver.resolve(7L);

        assertThat(result.categoryScores()).containsExactly(new CategoryScore("water_score", 0.66));
        assertThat(result.isConsistent("water_score")).isFalse();
    }

    // ── 피부타입 계산(V17) ────────────────────────────────────────────────────────────────

    private static final List<SurveyQuestion> V24_OIL_QUESTIONS = List.of(
            flag("AVOIDANCE"), flag("SKIN_TYPE_CHECK"),
            core("WATER_CORE_V24", "water_score", 50), core("WATER_SITUATIONAL_V24", "water_score", 50),
            core("OILY_INTENSITY_CORE_V24", "oily_intensity_score", 50),
            core("OILY_INTENSITY_SITUATIONAL_V24", "oily_intensity_score", 50)
    );

    @Test
    @DisplayName("T존·볼·건조감 답으로 피부타입을 계산하고 출처를 COMPUTED 로 표시한다 — 자기 선언보다 우선")
    void resolveFromSubmission_computesSkinTypeFromOilAndWaterAnswers() {
        given(surveyQuestionRepository.findAllOrdered()).willReturn(V24_OIL_QUESTIONS);
        catalog("AVOIDANCE");
        catalog("OILY_INTENSITY_CORE_V24", option("OILY_INTENSITY_CORE_V24", "NOTICEABLY_OILY", 25));
        catalog("OILY_INTENSITY_SITUATIONAL_V24", option("OILY_INTENSITY_SITUATIONAL_V24", "NOT_OILY", 100));
        catalog("SKIN_TYPE_CHECK", option("SKIN_TYPE_CHECK", "DRY", null));

        SurveyDerivedInput result = resolver.resolveFromSubmission(List.of(), List.of(
                new SubmitSurveyCommand.AnswerInput("OILY_INTENSITY_CORE_V24", List.of("NOTICEABLY_OILY")),
                new SubmitSurveyCommand.AnswerInput("OILY_INTENSITY_SITUATIONAL_V24", List.of("NOT_OILY")),
                new SubmitSurveyCommand.AnswerInput("SKIN_TYPE_CHECK", List.of("DRY"))));

        assertThat(result.skinTypeCode()).isEqualTo("combination");
        assertThat(result.skinTypeSource()).isEqualTo(SkinTypeClassifier.Source.COMPUTED);
    }

    @Test
    @DisplayName("어드민이 자기 선언 우선을 켜면 자기 선언을 쓰고 출처는 SELF_DECLARED")
    void resolveFromSubmission_prefersSelfDeclaredWhenRuleSaysSo() {
        given(surveyQuestionRepository.findAllOrdered()).willReturn(V24_OIL_QUESTIONS);
        given(skinTypeRuleRepository.find()).willReturn(Optional.of(
                new SkinTypeRule("OILY_INTENSITY_CORE_V24", "OILY_INTENSITY_SITUATIONAL_V24", 50, 75, 40, true)));
        catalog("AVOIDANCE");
        catalog("OILY_INTENSITY_CORE_V24", option("OILY_INTENSITY_CORE_V24", "NOTICEABLY_OILY", 25));
        catalog("OILY_INTENSITY_SITUATIONAL_V24", option("OILY_INTENSITY_SITUATIONAL_V24", "NOT_OILY", 100));
        catalog("SKIN_TYPE_CHECK", option("SKIN_TYPE_CHECK", "DRY", null));

        SurveyDerivedInput result = resolver.resolveFromSubmission(List.of(), List.of(
                new SubmitSurveyCommand.AnswerInput("OILY_INTENSITY_CORE_V24", List.of("NOTICEABLY_OILY")),
                new SubmitSurveyCommand.AnswerInput("OILY_INTENSITY_SITUATIONAL_V24", List.of("NOT_OILY")),
                new SubmitSurveyCommand.AnswerInput("SKIN_TYPE_CHECK", List.of("DRY"))));

        assertThat(result.skinTypeCode()).isEqualTo("dry");
        assertThat(result.skinTypeSource()).isEqualTo(SkinTypeClassifier.Source.SELF_DECLARED);
    }
}
