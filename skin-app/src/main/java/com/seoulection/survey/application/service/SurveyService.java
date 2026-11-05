package com.seoulection.survey.application.service;

import com.seoulection.skin.application.service.SkinAnalyzerFeatureCatalog;
import com.seoulection.survey.application.dto.command.SubmitSurveyCommand;
import com.seoulection.survey.application.dto.result.MySurveyResult;
import com.seoulection.survey.application.dto.result.SurveyQuestionsResult;
import com.seoulection.survey.application.dto.result.SurveyResult;
import com.seoulection.survey.domain.entity.SurveyAnswer;
import com.seoulection.survey.domain.entity.SurveyQuestion;
import com.seoulection.survey.application.port.out.SurveyAnswerRepository;
import com.seoulection.survey.application.port.out.SurveyOptionRepository;
import com.seoulection.survey.application.port.out.SurveyQuestionRepository;
import com.seoulection.survey.domain.vo.AvoidIngredientNames;
import com.seoulection.survey.domain.vo.SurveyOptionCatalog;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 설문 유스케이스 orchestration.
 *
 * <p>검증 규칙(모르는 코드·비활성 코드·단독 선택 항목)은 {@link SurveyOptionCatalog}가 강제한다 —
 * 서비스는 카탈로그를 <b>가져다 붙이는</b> 일만 하고 분기 로직을 두지 않는다.
 */
@Service
@RequiredArgsConstructor
public class SurveyService {

    /** 제출 요청의 {@code avoidances} 필드와 대응하는 문항 키. 이 문항만 전용 필드로 남기고 나머지는 제네릭하게 다룬다. */
    private static final String AVOIDANCE = "AVOIDANCE";

    private final SkinAnalyzerFeatureCatalog skinAnalyzerFeatureCatalog;
    private final SurveyAnswerRepository surveyAnswerRepository;
    private final SurveyOptionRepository surveyOptionRepository;
    private final SurveyQuestionRepository surveyQuestionRepository;

    /** 제출/교체(문항별 upsert). 저장된 답을 결과로 돌려준다. */
    public SurveyResult submit(SubmitSurveyCommand command) {
        if (command.answers().stream().anyMatch(a -> AVOIDANCE.equals(a.questionKey()))) {
            // AVOIDANCE는 전용 필드(avoidances)로만 받는다 — answers에 섞이면 같은 문항 키로 두 행을
            // 동시에 upsert하려 들어 unique(user_id, question_key) 위반으로 500이 샌다. 여기서 400으로 막는다.
            throw new IllegalArgumentException("Submit the '%s' question through avoidances, not answers.".formatted(AVOIDANCE));
        }

        Instant now = Instant.now();
        Set<String> catalogKeys = Stream.concat(
                        Stream.of(AVOIDANCE),
                        command.answers().stream().map(SubmitSurveyCommand.AnswerInput::questionKey))
                .filter(key -> !AvoidIngredientNames.QUESTION_KEY.equals(key))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<String, SurveyOptionCatalog> catalogs = surveyOptionRepository.findCatalogs(catalogKeys);

        List<SurveyAnswer> toSave = Stream.concat(
                Stream.of(SurveyAnswer.of(
                        AVOIDANCE, normalize(AVOIDANCE, command.avoidances(), catalogs), now)),
                command.answers().stream()
                        .map(input -> SurveyAnswer.of(
                                input.questionKey(),
                                normalize(input.questionKey(), input.codes(), catalogs),
                                now))
        ).toList();

        List<SurveyAnswer> saved = surveyAnswerRepository.saveAll(command.userId(), toSave);
        return SurveyResult.from(AVOIDANCE, orderByQuestion(saved));
    }

    /** 내 설문 조회. 제출한 적 없으면 {@code response == null}(오류 아님, skin/me 패턴). */
    public MySurveyResult findMine(Long userId) {
        List<SurveyAnswer> answers = surveyAnswerRepository.findByUserId(userId);
        if (answers.isEmpty()) {
            return MySurveyResult.empty();
        }
        return new MySurveyResult(SurveyResult.from(AVOIDANCE, orderByQuestion(answers)));
    }

    /**
     * 설문 화면이 그릴 문항·활성 선택지. 관리자가 어드민에서 고친 결과가 여기로 나온다.
     *
     * <p>비활성(soft delete) 문항은 뺀다 — {@link SurveyOptionCatalog#activeOptions()}가 선택지에서 하는
     * 일을 문항 단위로도 똑같이 한다.
     */
    public SurveyQuestionsResult findQuestions() {
        // 분석기 신뢰 지표는 한 번만 읽는다(문항마다 읽으면 문항 수만큼 쿼리).
        java.util.Set<String> photoCoveredKeys = skinAnalyzerFeatureCatalog.trustedKeySet();
        List<SurveyQuestion> activeQuestions = surveyQuestionRepository.findAllOrdered().stream()
                .filter(SurveyQuestion::active)
                .toList();
        Map<String, SurveyOptionCatalog> catalogs = surveyOptionRepository.findCatalogs(
                activeQuestions.stream().map(SurveyQuestion::questionKey).toList());
        List<SurveyQuestionsResult.Question> questions = activeQuestions.stream()
                .map(q -> SurveyQuestionsResult.question(q, catalog(catalogs, q.questionKey()),
                        q.featureKey() != null && photoCoveredKeys.contains(q.featureKey())))
                .toList();
        return new SurveyQuestionsResult(questions);
    }

    private List<String> normalize(
            String questionKey,
            List<String> submittedCodes,
            Map<String, SurveyOptionCatalog> catalogs
    ) {
        // 이름으로 고른 기피 성분은 선택지 마스터가 없다 — 카탈로그 대신 이름 규칙으로 정규화한다.
        if (AvoidIngredientNames.QUESTION_KEY.equals(questionKey)) {
            return AvoidIngredientNames.normalize(submittedCodes);
        }
        return catalog(catalogs, questionKey).normalize(submittedCodes);
    }

    private static SurveyOptionCatalog catalog(Map<String, SurveyOptionCatalog> catalogs, String questionKey) {
        SurveyOptionCatalog catalog = catalogs.get(questionKey);
        if (catalog == null) {
            throw new IllegalStateException("Survey option catalog was not loaded: " + questionKey);
        }
        return catalog;
    }

    /** 응답 배열의 문항 순서를 {@code GET /survey/questions}와 동일하게 맞춘다(문항 노출 순서). */
    private List<SurveyAnswer> orderByQuestion(List<SurveyAnswer> answers) {
        List<String> order = surveyQuestionRepository.findAllOrdered().stream()
                .map(SurveyQuestion::questionKey)
                .toList();
        return answers.stream()
                .sorted(Comparator.comparingInt(a -> order.indexOf(a.questionKey())))
                .toList();
    }
}
