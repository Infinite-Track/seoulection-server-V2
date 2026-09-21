package com.seoulection.survey.application.service;

import com.seoulection.skin.domain.vo.CategoryScore;
import com.seoulection.survey.application.dto.command.SubmitSurveyCommand;
import com.seoulection.survey.application.dto.result.SurveyDerivedInput;
import com.seoulection.survey.domain.entity.SurveyAnswer;
import com.seoulection.survey.domain.entity.SurveyOption;
import com.seoulection.survey.application.port.out.SurveyAnswerRepository;
import com.seoulection.survey.application.port.out.SurveyOptionRepository;
import com.seoulection.survey.domain.vo.SurveyOptionCatalog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

/**
 * 설문 답 → 추천 계산 입력 변환 규칙 검증. 어드민이 옵션 점수를 바꾸면 다음 호출부터 바로
 * 반영돼야 하므로(캐시 없음), 이 테스트는 매번 {@link SurveyOptionRepository}를 새로 찌르는지도
 * 간접적으로 확인한다 — mock으로 매 테스트마다 다른 카탈로그를 준다.
 */
@ExtendWith(MockitoExtension.class)
class SurveyFeatureResolverTest {

    @Mock
    SurveyAnswerRepository surveyAnswerRepository;

    @Mock
    SurveyOptionRepository surveyOptionRepository;

    @InjectMocks
    SurveyFeatureResolver resolver;

    private static SurveyOption option(String questionKey, String code, Integer value) {
        return new SurveyOption(1L, questionKey, code, code, value, 1, true, true);
    }

    private static SurveyAnswer answer(String questionKey, String code) {
        return new SurveyAnswer(questionKey, List.of(code), Instant.parse("2026-07-17T00:00:00Z"));
    }

    @Test
    @DisplayName("AVOIDANCE 답은 코드 그대로 avoidances로 나간다")
    void resolve_extractsAvoidanceCodes() {
        given(surveyAnswerRepository.findByUserId(7L)).willReturn(List.of(
                new SurveyAnswer(
                        "AVOIDANCE",
                        List.of("PREGNANT", "FRAGRANCE_ALLERGY"),
                        Instant.parse("2026-07-17T00:00:00Z")
                )
        ));

        SurveyDerivedInput result = resolver.resolve(7L);

        assertThat(result.avoidances()).containsExactly("PREGNANT", "FRAGRANCE_ALLERGY");
        assertThat(result.categoryScores()).isEmpty();
    }

    @Test
    @DisplayName("건강 정보에 동의하지 않은 비회원(avoidances 없음)도 기피 성분 문항의 그룹·이름은 그대로 나간다")
    void resolveFromSubmission_keepsAvoidIngredientsWithoutHealthAnswers() {
        given(surveyOptionRepository.findCatalog("AVOIDANCE")).willReturn(
                SurveyOptionCatalog.of("AVOIDANCE", List.of(option("AVOIDANCE", "PREGNANT", null))));
        given(surveyOptionRepository.findCatalog("AVOID_INGREDIENT")).willReturn(
                SurveyOptionCatalog.of("AVOID_INGREDIENT", List.of(
                        new SurveyOption(1L, "AVOID_INGREDIENT", "FRAGRANCE", "Fragrance", null, 1, false, true),
                        new SurveyOption(2L, "AVOID_INGREDIENT", "DRYING_ALCOHOL", "Drying alcohol", null, 3, false, true))));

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
        then(surveyOptionRepository).should(org.mockito.Mockito.never()).findCatalog("AVOID_INGREDIENT_NAME");
    }

    @Test
    @DisplayName("직접·상황형 두 문항을 다 답했으면 옵션 점수를 평균해 0~1 스케일로 만든다")
    void resolve_averagesDirectAndSituationalAnswers() {
        given(surveyAnswerRepository.findByUserId(7L)).willReturn(List.of(
                answer("WATER_DIRECT", "WATER_VERY_DRY"),
                answer("WATER_SITUATIONAL", "WATER_SIT_COMFORTABLE")
        ));
        given(surveyOptionRepository.findCatalog("WATER_DIRECT")).willReturn(
                SurveyOptionCatalog.of("WATER_DIRECT", List.of(option("WATER_DIRECT", "WATER_VERY_DRY", 0)))
        );
        given(surveyOptionRepository.findCatalog("WATER_SITUATIONAL")).willReturn(
                SurveyOptionCatalog.of(
                        "WATER_SITUATIONAL",
                        List.of(option("WATER_SITUATIONAL", "WATER_SIT_COMFORTABLE", 66))
                )
        );

        SurveyDerivedInput result = resolver.resolve(7L);

        assertThat(result.categoryScores()).containsExactly(
                new CategoryScore("water_score", "Hydration", 33.0 / 100.0)
        );
    }

    @Test
    @DisplayName("한쪽만 답했으면 그 값 하나만 쓴다")
    void resolve_usesSingleAnswerWhenOnlyOneQuestionAnswered() {
        given(surveyAnswerRepository.findByUserId(7L)).willReturn(List.of(
                answer("ROUGH_DIRECT", "ROUGH_VERY_SMOOTH")
        ));
        given(surveyOptionRepository.findCatalog("ROUGH_DIRECT")).willReturn(
                SurveyOptionCatalog.of("ROUGH_DIRECT", List.of(option("ROUGH_DIRECT", "ROUGH_VERY_SMOOTH", 100)))
        );

        SurveyDerivedInput result = resolver.resolve(7L);

        assertThat(result.categoryScores()).containsExactly(
                new CategoryScore("rough_score", "Texture", 1.0)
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
    }

    @Test
    @DisplayName("두 문항 중 하나만 답한 특징 외의 나머지는 만들지 않는다")
    void resolve_omitsFeaturesWithNoAnswerAtAll() {
        given(surveyAnswerRepository.findByUserId(7L)).willReturn(List.of(
                answer("PORES_DIRECT", "PORES_BARELY_VISIBLE")
        ));
        given(surveyOptionRepository.findCatalog("PORES_DIRECT")).willReturn(
                SurveyOptionCatalog.of("PORES_DIRECT", List.of(
                        option("PORES_DIRECT", "PORES_BARELY_VISIBLE", 100)))
        );

        SurveyDerivedInput result = resolver.resolve(7L);

        // 나머지 특징은 아예 답이 없으니 findCatalog을 부르지도 않고, 결과에도 없다.
        assertThat(result.categoryScores()).containsExactly(
                new CategoryScore("pores_score", "Pores", 1.0)
        );
        assertThat(result.isConsistent("pores_score")).isTrue();
    }

    @Test
    @DisplayName("PHOTO_SUBSTITUTE 문항은 직접형 하나뿐이라 평균 없이 그 값을 그대로 쓴다")
    void resolve_photoSubstituteQuestion_usesSingleAnswerDirectly() {
        given(surveyAnswerRepository.findByUserId(7L)).willReturn(List.of(
                answer("ACNE_DIRECT", "ACNE_MODERATE")
        ));
        given(surveyOptionRepository.findCatalog("ACNE_DIRECT")).willReturn(
                SurveyOptionCatalog.of("ACNE_DIRECT", List.of(option("ACNE_DIRECT", "ACNE_MODERATE", 25)))
        );

        SurveyDerivedInput result = resolver.resolve(7L);

        assertThat(result.categoryScores()).containsExactly(
                new CategoryScore("acne_score", "Acne", 0.25)
        );
    }

    @Test
    @DisplayName("유분 직접형·상황형 답변은 유효한 선택지 점수의 평균으로 계산한다")
    void resolve_averagesOilDirectAndSituationalAnswers() {
        given(surveyAnswerRepository.findByUserId(7L)).willReturn(List.of(
                answer("OILY_INTENSITY_DIRECT", "OILY_T_ZONE"),
                answer("OILY_INTENSITY_SITUATIONAL", "OILY_SIT_END_OF_DAY")
        ));
        given(surveyOptionRepository.findCatalog("OILY_INTENSITY_DIRECT")).willReturn(
                SurveyOptionCatalog.of("OILY_INTENSITY_DIRECT", List.of(
                        option("OILY_INTENSITY_DIRECT", "OILY_T_ZONE", 33)))
        );
        given(surveyOptionRepository.findCatalog("OILY_INTENSITY_SITUATIONAL")).willReturn(
                SurveyOptionCatalog.of("OILY_INTENSITY_SITUATIONAL", List.of(
                        option("OILY_INTENSITY_SITUATIONAL", "OILY_SIT_END_OF_DAY", 66)))
        );

        SurveyDerivedInput result = resolver.resolve(7L);

        assertThat(result.categoryScores()).containsExactly(
                new CategoryScore("oily_intensity_score", "Oiliness", 49.5 / 100.0)
        );
        assertThat(result.isConsistent("oily_intensity_score")).isTrue();
    }

    @Test
    @DisplayName("민감도 직접형·상황형 답변은 두 선택지 점수의 평균으로 계산한다")
    void resolve_averagesSensitivityDirectAndSituationalAnswers() {
        given(surveyAnswerRepository.findByUserId(7L)).willReturn(List.of(
                answer("SENSITIVITY_DIRECT", "SENSITIVITY_SENSITIVE"),
                answer("SENSITIVITY_SITUATIONAL", "SENSITIVITY_SIT_MILD_BRIEF")
        ));
        given(surveyOptionRepository.findCatalog("SENSITIVITY_DIRECT")).willReturn(
                SurveyOptionCatalog.of("SENSITIVITY_DIRECT", List.of(
                        option("SENSITIVITY_DIRECT", "SENSITIVITY_SENSITIVE", 33)))
        );
        given(surveyOptionRepository.findCatalog("SENSITIVITY_SITUATIONAL")).willReturn(
                SurveyOptionCatalog.of("SENSITIVITY_SITUATIONAL", List.of(
                        option("SENSITIVITY_SITUATIONAL", "SENSITIVITY_SIT_MILD_BRIEF", 66)))
        );

        SurveyDerivedInput result = resolver.resolve(7L);

        assertThat(result.categoryScores()).containsExactly(
                new CategoryScore("sensitivity_score", "Sensitivity", 0.495)
        );
        assertThat(result.isConsistent("sensitivity_score")).isTrue();
    }

    @Test
    @DisplayName("비회원 경로 — 저장 없이 이번 요청에 실려온 답만으로 검증·변환한다")
    void resolveFromSubmission_validatesAndResolvesWithoutPersisting() {
        given(surveyOptionRepository.findCatalog("AVOIDANCE")).willReturn(
                SurveyOptionCatalog.of("AVOIDANCE", List.of(option("AVOIDANCE", "PREGNANT", null)))
        );
        given(surveyOptionRepository.findCatalog("ACNE_DIRECT")).willReturn(
                SurveyOptionCatalog.of("ACNE_DIRECT", List.of(option("ACNE_DIRECT", "ACNE_CLEAR", 100)))
        );
        given(surveyOptionRepository.findCatalog("SKIN_TYPE_CHECK")).willReturn(
                SurveyOptionCatalog.of("SKIN_TYPE_CHECK", List.of(option("SKIN_TYPE_CHECK", "DRY", null)))
        );

        SurveyDerivedInput result = resolver.resolveFromSubmission(
                List.of("PREGNANT"),
                List.of(
                        new SubmitSurveyCommand.AnswerInput("ACNE_DIRECT", List.of("ACNE_CLEAR")),
                        new SubmitSurveyCommand.AnswerInput("SKIN_TYPE_CHECK", List.of("DRY"))
                )
        );

        assertThat(result.avoidances()).containsExactly("PREGNANT");
        assertThat(result.categoryScores()).containsExactly(new CategoryScore("acne_score", "Acne", 1.0));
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
        given(surveyOptionRepository.findCatalog("AVOIDANCE")).willReturn(
                SurveyOptionCatalog.of("AVOIDANCE", List.of(option("AVOIDANCE", "PREGNANT", null)))
        );

        assertThatThrownBy(() -> resolver.resolveFromSubmission(List.of("NOT_A_REAL_CODE"), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
