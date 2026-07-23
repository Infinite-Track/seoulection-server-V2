package com.seoulection.survey.application;

import com.seoulection.survey.application.dto.command.SubmitSurveyCommand;
import com.seoulection.survey.application.dto.result.MySurveyResult;
import com.seoulection.survey.application.dto.result.SurveyQuestionsResult;
import com.seoulection.survey.application.dto.result.SurveyResult;
import com.seoulection.survey.domain.entity.SurveyResponse;
import com.seoulection.survey.domain.enums.SurveyQuestionKey;
import com.seoulection.survey.domain.repository.SurveyOptionRepository;
import com.seoulection.survey.domain.repository.SurveyQuestionRepository;
import com.seoulection.survey.domain.repository.SurveyResponseRepository;
import com.seoulection.survey.domain.vo.SurveyOptionCatalog;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

/**
 * 설문 유스케이스 orchestration.
 *
 * <p>검증 규칙(모르는 코드·비활성 코드·단독 선택 항목)은 {@link SurveyOptionCatalog}가 강제한다 —
 * 서비스는 카탈로그를 <b>가져다 붙이는</b> 일만 하고 분기 로직을 두지 않는다.
 */
@Service
@RequiredArgsConstructor
public class SurveyService {

    private final SurveyResponseRepository surveyResponseRepository;
    private final SurveyOptionRepository surveyOptionRepository;
    private final SurveyQuestionRepository surveyQuestionRepository;

    /** 제출/교체(사용자당 1건 upsert). 저장된 응답을 결과로 돌려준다. */
    public SurveyResult submit(SubmitSurveyCommand command) {
        SurveyResponse response = SurveyResponse.of(
                command.userId(),
                normalize(SurveyQuestionKey.AVOIDANCE, command.avoidances()),
                normalize(SurveyQuestionKey.CONCERN, command.concerns()),
                Instant.now());
        return SurveyResult.from(surveyResponseRepository.save(response));
    }

    /** 내 설문 조회. 제출한 적 없으면 {@code response == null}(오류 아님, skin/me 패턴). */
    public MySurveyResult findMine(Long userId) {
        return surveyResponseRepository.findByUserId(userId)
                .map(SurveyResult::from)
                .map(MySurveyResult::new)
                .orElseGet(MySurveyResult::empty);
    }

    /** 설문 화면이 그릴 문항·활성 선택지. 관리자가 어드민에서 고친 결과가 여기로 나온다. */
    public SurveyQuestionsResult findQuestions() {
        List<SurveyQuestionsResult.Question> questions = surveyQuestionRepository.findAllOrdered().stream()
                .map(q -> SurveyQuestionsResult.question(q, surveyOptionRepository.findCatalog(q.questionKey())))
                .toList();
        return new SurveyQuestionsResult(questions);
    }

    private List<String> normalize(SurveyQuestionKey questionKey, List<String> submittedCodes) {
        return surveyOptionRepository.findCatalog(questionKey).normalize(submittedCodes);
    }
}
