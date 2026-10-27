package com.seoulection.skin.domain.exception;

/**
 * 설문만 리포트를 만들려는데 점수로 바꿀 설문 답이 없다 — 설문을 먼저 제출해야 한다.
 * HTTP 매핑은 {@link com.seoulection.config.SkinExceptionAdvice}가 맡는다(400 {@code SURVEY_REQUIRED}).
 */
public class SurveyNotSubmittedException extends RuntimeException {

    public SurveyNotSubmittedException(Long userId) {
        super("설문 답이 없어 설문 리포트를 만들 수 없다 userId=" + userId);
    }
}
