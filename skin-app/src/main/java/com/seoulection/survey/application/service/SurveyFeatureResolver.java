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
import com.seoulection.survey.application.port.out.SurveyAnswerRepository;
import com.seoulection.survey.application.port.out.SurveyOptionRepository;
import com.seoulection.survey.application.port.out.SkinTypeRuleRepository;
import com.seoulection.survey.application.port.out.SurveyQuestionRepository;
import com.seoulection.survey.domain.entity.SkinTypeRule;
import com.seoulection.survey.domain.vo.AvoidIngredientNames;
import com.seoulection.survey.domain.vo.SurveyOptionCatalog;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 설문 답을 추천 계산 입력({@link SurveyDerivedInput})으로 옮긴다.
 *
 * <p><b>어느 문항이 어느 지표에 몇 %로 들어가는지는 데이터다</b>({@code survey_question.feature_key / weight / role},
 * V11). 전에는 이 클래스의 고정 목록이 그걸 정해서 관리자가 어드민에서 새 문항을 만들어도 추천 계산에는
 * 조용히 빠졌다. 지금은 문항·선택지·정책을 <b>호출마다 다시 읽는다</b>(캐시 없음) — 어드민 수정이 재배포 없이
 * 다음 추천 요청부터 반영돼야 하기 때문이다.
 *
 * <p>계산 규칙:
 * <ul>
 *   <li>지표 점수 = Σ(답한 SCORE 문항의 선택지 value × weight) ÷ Σ(답한 SCORE 문항의 weight). "Not sure"(value null)는
 *       답하지 않은 것으로 본다 — 두 문항 중 하나만 답해도 나머지로 계산되는 이유.</li>
 *   <li>답한 SCORE 비중 합이 전체 SCORE 비중의 {@link SkinScorePolicy#minAnsweredWeight()} 미만이면 그 지표는 만들지 않는다.
 *       recommendation-server의 fallback이 "이 특징은 안 따진다"로 처리한다.</li>
 *   <li>고른 선택지에 {@link SurveyOption#capsFeatureAt()}가 있으면 그 지표 점수에 상한을 건다(결절 "예" → 여드름 ≤ 25).</li>
 *   <li>{@link SurveyQuestionRole#MODIFIER} 문항은 산식에 넣지 않고 {@link SurveyDerivedInput#modifiers()}로만 전달한다.</li>
 *   <li><b>비활성 문항의 답도 버리지 않는다.</b> 설문을 개편하면 옛 문항은 {@code active = false}가 되지만, 아직 새 설문을
 *       다시 하지 않은 사용자는 옛 답으로 계속 추천을 받아야 한다. 지표마다 <b>활성 문항의 답이 하나라도 있으면 활성
 *       문항만</b>으로, 하나도 없으면 비활성 문항의 답으로 계산한다(둘을 섞지 않는다 — 새 설문을 한 사용자의 점수에
 *       옛 답이 끼어들면 안 된다).</li>
 *   <li>AVOIDANCE·AVOID_INGREDIENT는 코드를 그대로, SKIN_TYPE_CHECK는 소문자 코드를 넘긴다(NOT_SURE 는 null).</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class SurveyFeatureResolver {

    /** 제출 요청의 avoidances 필드와 대응하는 문항 키. */
    public static final String AVOIDANCE = "AVOIDANCE";

    /** 선호로 피하는 성분 그룹 문항. 선택 코드가 곧 product 쪽 성분 그룹 코드다. */
    public static final String AVOID_INGREDIENT = "AVOID_INGREDIENT";

    private static final String SKIN_TYPE_CHECK = "SKIN_TYPE_CHECK";

    /** SKIN_TYPE_CHECK 의 "잘 모르겠다" 선택지 코드(V16). 피부타입 null 로 다룬다. */
    private static final String SKIN_TYPE_NOT_SURE = "NOT_SURE";

    /** 피부타입 계산(건성/일반 구분)에 쓰는 건조감 지표. */
    private static final String WATER_FEATURE_KEY = "water_score";

    /**
     * 같은 지표의 SCORE 답끼리 "일관됐다"고 볼 최대 차이(0~100 점수 기준). 5칸 척도(0/25/50/75/100, V2.4)에서는
     * 한 칸 차이(25)는 통과하고 두 칸(50)은 걸린다. 4칸 척도(0/33/66/100)의 한 칸도 통과한다.
     */
    static final int CONSISTENT_SPREAD = 33;

    /** 정책 행이 없는 지표(있어선 안 되지만 FK가 없는 테스트 환경 등)에 쓰는 기본 최소 응답 비중. V11 기본값과 같다. */
    private static final double DEFAULT_MIN_ANSWERED_WEIGHT = 0.5;

    private final SurveyAnswerRepository surveyAnswerRepository;
    private final SurveyOptionRepository surveyOptionRepository;
    private final SurveyQuestionRepository surveyQuestionRepository;
    private final SkinScorePolicyRepository skinScorePolicyRepository;
    private final SkinTypeRuleRepository skinTypeRuleRepository;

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

        Set<String> catalogKeys = answers.stream()
                .map(SubmitSurveyCommand.AnswerInput::questionKey)
                .filter(key -> !AvoidIngredientNames.QUESTION_KEY.equals(key))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        catalogKeys.add(AVOIDANCE);
        Map<String, SurveyOptionCatalog> catalogs = surveyOptionRepository.findCatalogs(catalogKeys);

        Map<String, List<String>> codesByQuestion = new HashMap<>();
        codesByQuestion.put(AVOIDANCE, catalog(catalogs, AVOIDANCE).normalize(avoidances));
        for (SubmitSurveyCommand.AnswerInput input : answers) {
            codesByQuestion.put(input.questionKey(),
                    AvoidIngredientNames.QUESTION_KEY.equals(input.questionKey())
                            ? AvoidIngredientNames.normalize(input.codes())
                            : catalog(catalogs, input.questionKey()).normalize(input.codes()));
        }

        return resolveFrom(codesByQuestion, catalogs);
    }

    private SurveyDerivedInput resolveFrom(Map<String, List<String>> codesByQuestion) {
        return resolveFrom(codesByQuestion, Map.of());
    }

    private SurveyDerivedInput resolveFrom(
            Map<String, List<String>> codesByQuestion,
            Map<String, SurveyOptionCatalog> preloadedCatalogs
    ) {
        List<String> avoidances = codesByQuestion.getOrDefault(AVOIDANCE, List.of());

        // 지표에 묶인 문항을 비활성까지 본다(옛 답 보존 — 클래스 주석). 답이 없는 문항은 선택지 카탈로그를 조회하지 않는다.
        List<SurveyQuestion> featureQuestions = surveyQuestionRepository.findAllOrdered().stream()
                .filter(q -> q.featureKey() != null)
                .toList();
        Set<String> missingCatalogKeys = featureQuestions.stream()
                .map(SurveyQuestion::questionKey)
                .filter(questionKey -> hasCodes(codesByQuestion, questionKey))
                .filter(questionKey -> !preloadedCatalogs.containsKey(questionKey))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<String, SurveyOptionCatalog> catalogs = new HashMap<>(preloadedCatalogs);
        if (!missingCatalogKeys.isEmpty()) {
            catalogs.putAll(surveyOptionRepository.findCatalogs(missingCatalogKeys));
        }

        Map<String, SurveyOption> selectedByQuestion = new HashMap<>();
        for (SurveyQuestion question : featureQuestions) {
            SurveyOption selected = resolveSelectedOption(question.questionKey(), codesByQuestion, catalogs);
            if (selected != null) {
                selectedByQuestion.put(question.questionKey(), selected);
            }
        }

        Map<String, SkinScorePolicy> policies = skinScorePolicyRepository.findAll().stream()
                .collect(Collectors.toMap(SkinScorePolicy::featureKey, Function.identity(), (a, b) -> a));

        // 지표 순서는 문항 노출 순서에서 처음 나타난 순서다 — 매 호출 같은 순서여야 응답 배열이 흔들리지 않는다.
        Map<String, List<SurveyQuestion>> questionsByFeature = featureQuestions.stream()
                .collect(Collectors.groupingBy(SurveyQuestion::featureKey, LinkedHashMap::new, Collectors.toList()));

        List<CategoryScore> categoryScores = new ArrayList<>();
        Set<String> consistentFeatureKeys = new LinkedHashSet<>();
        for (Map.Entry<String, List<SurveyQuestion>> entry : questionsByFeature.entrySet()) {
            String featureKey = entry.getKey();
            SkinScorePolicy policy = policies.get(featureKey);
            ResolvedFeature resolved = resolveFeature(featureKey, entry.getValue(), selectedByQuestion, policy);
            if (resolved == null) {
                continue;
            }
            categoryScores.add(resolved.score());
            if (resolved.consistent()) {
                consistentFeatureKeys.add(featureKey);
            }
        }

        Map<String, Double> modifiers = new LinkedHashMap<>();
        for (SurveyQuestion question : featureQuestions) {
            if (question.role() != SurveyQuestionRole.MODIFIER || !question.active()) continue;
            SurveyOption selected = selectedByQuestion.get(question.questionKey());
            if (selected != null && selected.value() != null) {
                modifiers.put(question.questionKey(), selected.value() / 100.0);
            }
        }

        boolean dermatologistReferral = selectedByQuestion.values().stream()
                .anyMatch(SurveyOption::referDermatologist);

        // 피부타입: T존·볼 답과 계산된 건조감으로 분류하고, 안 되는 조합이면 자기 선언(SKIN_TYPE_CHECK)으로.
        // 어느 문항이 T존·볼인지, 절단점, 자기 선언 우선 여부는 어드민 데이터(survey_skin_type_rule, V17)다 — 호출마다 읽는다.
        SkinTypeRule rule = skinTypeRuleRepository.find().orElse(SkinTypeRule.DEFAULT);
        SkinTypeClassifier.Resolution skinType = SkinTypeClassifier.classify(
                rule,
                selectedValue(selectedByQuestion, rule.tZoneQuestionKey()),
                selectedValue(selectedByQuestion, rule.cheekQuestionKey()),
                categoryScores.stream()
                        .filter(c -> WATER_FEATURE_KEY.equals(c.key()))
                        .map(c -> (int) Math.round(c.score() * 100))
                        .findFirst().orElse(null),
                resolveSkinTypeCode(codesByQuestion));
        List<String> avoidIngredientGroups = codesByQuestion.getOrDefault(AVOID_INGREDIENT, List.of());
        List<String> avoidIngredientNames =
                codesByQuestion.getOrDefault(AvoidIngredientNames.QUESTION_KEY, List.of());

        return new SurveyDerivedInput(
                avoidances, List.copyOf(categoryScores), skinType.code(), Set.copyOf(consistentFeatureKeys),
                avoidIngredientGroups, avoidIngredientNames, Map.copyOf(modifiers), dermatologistReferral,
                skinType.source());
    }

    /** 문항에 답했고 점수가 있는 선택지면 그 값(0~100), 아니면 null. */
    private static Integer selectedValue(Map<String, SurveyOption> selectedByQuestion, String questionKey) {
        SurveyOption selected = selectedByQuestion.get(questionKey);
        return selected == null ? null : selected.value();
    }

    private String resolveSkinTypeCode(Map<String, List<String>> codesByQuestion) {
        List<String> codes = codesByQuestion.get(SKIN_TYPE_CHECK);
        if (codes == null || codes.isEmpty()) {
            return null;
        }
        String code = codes.get(0);
        // "잘 모르겠다"(V16에서 추가)는 피부타입이 아니다 — 소문자로 넘기면 추천 서버가 not_sure 를 찾는다.
        if (SKIN_TYPE_NOT_SURE.equals(code)) {
            return null;
        }
        return code.toLowerCase();
    }

    private record ResolvedFeature(CategoryScore score, boolean consistent) {
    }

    /**
     * 한 지표의 점수. 활성 문항으로 먼저 계산하고, 활성 문항에 답이 하나도 없으면 비활성(개편 전) 문항의 답으로
     * 계산한다. 답이 모자라면 null.
     */
    private ResolvedFeature resolveFeature(
            String featureKey,
            List<SurveyQuestion> questions,
            Map<String, SurveyOption> selectedByQuestion,
            SkinScorePolicy policy
    ) {
        List<SurveyQuestion> active = questions.stream().filter(SurveyQuestion::active).toList();
        ResolvedFeature fromActive = resolveFeatureFrom(featureKey, active, selectedByQuestion, policy);
        if (fromActive != null || hasAnyAnswer(active, selectedByQuestion)) {
            // 활성 문항에 답이 있으면 그 결과가 null(최소 비중 미달)이어도 옛 답으로 메우지 않는다.
            return fromActive;
        }
        List<SurveyQuestion> legacy = questions.stream().filter(q -> !q.active()).toList();
        return resolveFeatureFrom(featureKey, legacy, selectedByQuestion, policy);
    }

    private static boolean hasAnyAnswer(List<SurveyQuestion> questions, Map<String, SurveyOption> selectedByQuestion) {
        return questions.stream().filter(SurveyQuestion::scoresFeature).anyMatch(q -> {
            SurveyOption selected = selectedByQuestion.get(q.questionKey());
            return selected != null && selected.value() != null;
        });
    }

    /** {@code questions}(활성 또는 비활성 한쪽)만으로 SCORE 문항 가중 평균 + 선택지 상한. */
    private ResolvedFeature resolveFeatureFrom(
            String featureKey,
            List<SurveyQuestion> questions,
            Map<String, SurveyOption> selectedByQuestion,
            SkinScorePolicy policy
    ) {
        List<SurveyQuestion> core = questions.stream().filter(SurveyQuestion::scoresFeature).toList();
        int totalWeight = core.stream().mapToInt(SurveyQuestion::weight).sum();

        int answeredWeight = 0;
        double weightedSum = 0;
        List<Integer> answeredValues = new ArrayList<>();
        for (SurveyQuestion question : core) {
            SurveyOption selected = selectedByQuestion.get(question.questionKey());
            if (selected == null || selected.value() == null) continue;
            answeredValues.add(selected.value());
            answeredWeight += question.weight();
            weightedSum += selected.value() * (double) question.weight();
        }
        if (answeredValues.isEmpty()) {
            return null;
        }

        double minRatio = policy == null ? DEFAULT_MIN_ANSWERED_WEIGHT : policy.minAnsweredWeight();
        if (totalWeight > 0 && answeredWeight < minRatio * totalWeight - 1e-9) {
            return null;
        }

        // 비중이 전부 0인(관리자가 그렇게 둔) 지표는 단순 평균으로 떨어진다 — 0으로 나누지 않는다.
        double score = answeredWeight > 0
                ? weightedSum / answeredWeight
                : answeredValues.stream().mapToInt(Integer::intValue).average().orElseThrow();

        // 상한은 역할과 무관하게 이 지표에 묶인 모든 문항의 선택지에서 찾는다(결절 FLAG 문항이 여드름 점수를 누른다).
        for (SurveyQuestion question : questions) {
            SurveyOption selected = selectedByQuestion.get(question.questionKey());
            if (selected != null && selected.capsFeatureAt() != null) {
                score = Math.min(score, selected.capsFeatureAt());
            }
        }

        // 지표의 문항을 전부 답했을 때만 "일관"을 판단한다. 한 문항만 답한(partial) 지표는 어긋남을 확인할 길이 없으므로
        // 일관으로 표시하지 않는다 — 사용자에게 과도한 확신을 주지 않기 위해(통합본 V2.4 3장). 문항이 하나뿐인
        // 지표(옛 PHOTO_SUBSTITUTE 문항)는 그 하나를 답하면 전부 답한 것이라 일관이다.
        boolean consistent = answeredWeight == totalWeight
                && answeredValues.stream().mapToInt(Integer::intValue).max().orElseThrow()
                - answeredValues.stream().mapToInt(Integer::intValue).min().orElseThrow() <= CONSISTENT_SPREAD;

        return new ResolvedFeature(new CategoryScore(featureKey, score / 100.0), consistent);
    }

    /** 이 문항에 답했으면 고른 선택지(첫 코드 기준), 아니면 null. 답이 없으면 카탈로그를 읽지 않는다. */
    private static boolean hasCodes(Map<String, List<String>> codesByQuestion, String questionKey) {
        List<String> codes = codesByQuestion.get(questionKey);
        return codes != null && !codes.isEmpty();
    }

    private SurveyOption resolveSelectedOption(
            String questionKey,
            Map<String, List<String>> codesByQuestion,
            Map<String, SurveyOptionCatalog> catalogs
    ) {
        List<String> codes = codesByQuestion.get(questionKey);
        if (codes == null || codes.isEmpty()) {
            return null;
        }
        String selectedCode = codes.get(0);
        return catalog(catalogs, questionKey).options().stream()
                .filter(option -> option.code().equals(selectedCode))
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    private static SurveyOptionCatalog catalog(
            Map<String, SurveyOptionCatalog> catalogs,
            String questionKey
    ) {
        SurveyOptionCatalog catalog = catalogs.get(questionKey);
        if (catalog == null) {
            throw new IllegalStateException("Survey option catalog was not loaded: " + questionKey);
        }
        return catalog;
    }
}
