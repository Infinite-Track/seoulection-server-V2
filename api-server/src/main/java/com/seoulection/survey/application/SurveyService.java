package com.seoulection.survey.application;

import com.seoulection.survey.application.dto.command.SubmitSurveyCommand;
import com.seoulection.survey.application.dto.result.MySurveyResult;
import com.seoulection.survey.application.dto.result.SurveyResult;
import com.seoulection.survey.domain.entity.SurveyResponse;
import com.seoulection.survey.domain.repository.SurveyResponseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * 설문 유스케이스 orchestration.
 *
 * <p>도메인 불변식("해당 없음" 단독, 중복 제거)은 {@link SurveyResponse#of}가 강제한다 — 서비스는 분기 로직을 두지 않는다.
 */
@Service
@RequiredArgsConstructor
public class SurveyService {

    private final SurveyResponseRepository surveyResponseRepository;

    /** 제출/교체(사용자당 1건 upsert). 저장된 응답을 결과로 돌려준다. */
    public SurveyResult submit(SubmitSurveyCommand command) {
        SurveyResponse response = SurveyResponse.of(
                command.userId(), command.avoidances(), command.concerns(), Instant.now());
        return SurveyResult.from(surveyResponseRepository.save(response));
    }

    /** 내 설문 조회. 제출한 적 없으면 {@code response == null}(오류 아님, skin/me 패턴). */
    public MySurveyResult findMine(Long userId) {
        return surveyResponseRepository.findByUserId(userId)
                .map(SurveyResult::from)
                .map(MySurveyResult::new)
                .orElseGet(MySurveyResult::empty);
    }
}
