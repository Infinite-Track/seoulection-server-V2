package com.seoulection.survey.application.service;

import com.seoulection.skin.domain.vo.CategoryScore;
import com.seoulection.survey.application.dto.command.SubmitSurveyCommand;
import com.seoulection.survey.application.dto.result.SurveyDerivedInput;
import com.seoulection.survey.domain.vo.AvoidIngredientNames;
import com.seoulection.survey.domain.entity.SurveyAnswer;
import com.seoulection.survey.domain.entity.SurveyOption;
import com.seoulection.survey.application.port.out.SurveyAnswerRepository;
import com.seoulection.survey.application.port.out.SurveyOptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 설문 답을 추천 계산 입력({@link SurveyDerivedInput})으로 옮긴다.
 *
 * <p>AVOIDANCE는 코드를 그대로 넘긴다 — recommendation-server의 하드 필터가 코드 자체로 판단한다.
 * WATER/ROUGH/OILY/SENSITIVITY는 직접·상황형 두 문항의 {@link SurveyOption#value}(0~100)를 평균한다.
 * PHOTO_SUBSTITUTE 문항(BLACKHEAD/MELANIN/ACNE/RED_SPOT/WRINKLE)은 직접형 문항 하나의 값을
 * 그대로, 사진 분석과 같은 스케일(0.0~1.0)의 {@link CategoryScore}로 만든다. 문항이 전부 무응답이면
 * 그 특징은 아예 만들지 않는다 — recommendation-server 쪽 기존 fallback이 "이 특징은 안 따진다"로 처리한다.
 * SKIN_TYPE_CHECK는 코드를 소문자로 바꿔 {@code skin_type_code} 후보로 내놓는다(회원 경로는 지금 이 값을
 * 안 쓰고 사진에서 온 것을 그대로 쓴다 — 비회원 설문 전용 경로를 위한 것).
 *
 * <p>호출마다 {@link SurveyOptionRepository}를 다시 읽는다(캐시 없음) — 어드민이 어드민 화면에서
 * 선택지 점수를 바꾸면 재배포 없이 바로 다음 추천 요청부터 반영돼야 하기 때문이다.
 */
@Service
@RequiredArgsConstructor
public class SurveyFeatureResolver {

    /** 제출 요청의 avoidances 필드와 대응하는 문항 키. */
    public static final String AVOIDANCE = "AVOIDANCE";

    /** 선호로 피하는 성분 그룹 문항. 선택 코드가 곧 product 쪽 성분 그룹 코드다. */
    public static final String AVOID_INGREDIENT = "AVOID_INGREDIENT";

    private static final String SKIN_TYPE_CHECK = "SKIN_TYPE_CHECK";

    private record FeatureQuestions(String featureKey, String label, List<String> questionKeys) {
    }

    private static final List<FeatureQuestions> FEATURE_QUESTIONS = List.of(
            new FeatureQuestions("water_score", "Hydration", List.of("WATER_DIRECT", "WATER_SITUATIONAL")),
            new FeatureQuestions("rough_score", "Texture", List.of("ROUGH_DIRECT", "ROUGH_SITUATIONAL")),
            new FeatureQuestions("pores_score", "Pores", List.of("PORES_DIRECT")),
            new FeatureQuestions("oily_intensity_score", "Oiliness",
                    List.of("OILY_INTENSITY_DIRECT", "OILY_INTENSITY_SITUATIONAL")),
            new FeatureQuestions("sensitivity_score", "Sensitivity",
                    List.of("SENSITIVITY_DIRECT", "SENSITIVITY_SITUATIONAL")),
            // PHOTO_SUBSTITUTE 문항 — 직접형 하나뿐이라 평균 없이 그 값 그대로 쓴다.
            // 사진이 있으면 API 병합기가 항목별 신뢰도 정책으로 함께 반영한다.
            new FeatureQuestions("blackhead_score", "Blackheads", List.of("BLACKHEAD_DIRECT")),
            new FeatureQuestions("melanin_score", "Pigmentation", List.of("MELANIN_DIRECT")),
            new FeatureQuestions("acne_score", "Acne", List.of("ACNE_DIRECT")),
            new FeatureQuestions("red_spot_score", "Redness", List.of("RED_SPOT_DIRECT")),
            new FeatureQuestions("wrinkle_score", "Wrinkles", List.of("WRINKLE_DIRECT"))
    );

    private final SurveyAnswerRepository surveyAnswerRepository;
    private final SurveyOptionRepository surveyOptionRepository;

    /** 회원 경로 — 저장된(제출 완료된) 답을 읽는다. */
    public SurveyDerivedInput resolve(Long userId) {
        Map<String, List<String>> codesByQuestion = surveyAnswerRepository.findByUserId(userId).stream()
                .collect(Collectors.toMap(SurveyAnswer::questionKey, SurveyAnswer::codes));
        return resolveFrom(codesByQuestion);
    }

    /**
     * 비회원 "설문만" 경로 — 저장하지 않고 이번 요청에 실려온 답만으로 계산 입력을 만든다.
     * {@link com.seoulection.survey.domain.vo.SurveyOptionCatalog#normalize}로 검증까지 한다
     * ({@code SurveyService.submit}과 동일한 규칙 — 모르는 코드·단독 선택 위반은 400으로 거부).
     */
    public SurveyDerivedInput resolveFromSubmission(
            List<String> avoidances,
            List<SubmitSurveyCommand.AnswerInput> answers
    ) {
        if (answers.stream().anyMatch(a -> AVOIDANCE.equals(a.questionKey()))) {
            throw new IllegalArgumentException(
                    "Submit the '%s' question through avoidances, not answers.".formatted(AVOIDANCE));
        }

        Map<String, List<String>> codesByQuestion = new HashMap<>();
        codesByQuestion.put(AVOIDANCE, surveyOptionRepository.findCatalog(AVOIDANCE).normalize(avoidances));
        for (SubmitSurveyCommand.AnswerInput input : answers) {
            codesByQuestion.put(input.questionKey(),
                    AvoidIngredientNames.QUESTION_KEY.equals(input.questionKey())
                            ? AvoidIngredientNames.normalize(input.codes())
                            : surveyOptionRepository.findCatalog(input.questionKey()).normalize(input.codes()));
        }

        return resolveFrom(codesByQuestion);
    }

    private SurveyDerivedInput resolveFrom(Map<String, List<String>> codesByQuestion) {
        List<String> avoidances = codesByQuestion.getOrDefault(AVOIDANCE, List.of());

        List<ResolvedFeature> resolvedFeatures = FEATURE_QUESTIONS.stream()
                .map(featureQuestions -> resolveFeature(featureQuestions, codesByQuestion))
                .filter(Objects::nonNull)
                .toList();
        List<CategoryScore> categoryScores = resolvedFeatures.stream().map(ResolvedFeature::score).toList();
        Set<String> consistentFeatureKeys = resolvedFeatures.stream()
                .filter(ResolvedFeature::consistent)
                .map(feature -> feature.score().key())
                .collect(Collectors.toUnmodifiableSet());

        String skinTypeCode = resolveSkinTypeCode(codesByQuestion);

        List<String> avoidIngredientGroups = codesByQuestion.getOrDefault(AVOID_INGREDIENT, List.of());

        List<String> avoidIngredientNames =
                codesByQuestion.getOrDefault(AvoidIngredientNames.QUESTION_KEY, List.of());

        return new SurveyDerivedInput(
                avoidances, categoryScores, skinTypeCode, consistentFeatureKeys,
                avoidIngredientGroups, avoidIngredientNames);
    }

    private String resolveSkinTypeCode(Map<String, List<String>> codesByQuestion) {
        List<String> codes = codesByQuestion.get(SKIN_TYPE_CHECK);
        if (codes == null || codes.isEmpty()) {
            return null;
        }
        return codes.get(0).toLowerCase();
    }

    private record ResolvedFeature(CategoryScore score, boolean consistent) {
    }

    private ResolvedFeature resolveFeature(
            FeatureQuestions featureQuestions,
            Map<String, List<String>> codesByQuestion
    ) {
        List<Integer> answeredValues = featureQuestions.questionKeys().stream()
                .map(questionKey -> resolveAnsweredValue(questionKey, codesByQuestion))
                .filter(Objects::nonNull)
                .toList();

        if (answeredValues.isEmpty()) {
            return null;
        }

        double average = answeredValues.stream().mapToInt(Integer::intValue).average().orElseThrow();
        boolean consistent = featureQuestions.questionKeys().size() == 1
                || (answeredValues.size() == featureQuestions.questionKeys().size()
                && answeredValues.stream().mapToInt(Integer::intValue).max().orElseThrow()
                - answeredValues.stream().mapToInt(Integer::intValue).min().orElseThrow() <= 33);
        return new ResolvedFeature(
                new CategoryScore(featureQuestions.featureKey(), featureQuestions.label(), average / 100.0),
                consistent);
    }

    private Integer resolveAnsweredValue(String questionKey, Map<String, List<String>> codesByQuestion) {
        List<String> codes = codesByQuestion.get(questionKey);
        if (codes == null || codes.isEmpty()) {
            return null;
        }

        String selectedCode = codes.get(0);
        return surveyOptionRepository.findCatalog(questionKey).options().stream()
                .filter(option -> option.code().equals(selectedCode))
                .map(SurveyOption::value)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }
}
