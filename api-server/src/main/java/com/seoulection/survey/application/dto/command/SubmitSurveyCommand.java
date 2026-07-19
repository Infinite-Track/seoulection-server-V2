package com.seoulection.survey.application.dto.command;

import com.seoulection.survey.domain.enums.AvoidanceFlag;
import com.seoulection.survey.domain.enums.SkinConcern;

import java.util.List;

/**
 * 설문 제출 유스케이스 입력. 컨트롤러가 웹 request를 이것으로 번역하며 {@code userId}(인증 주체)를 주입한다
 * (application은 웹 타입을 모른다). 서비스는 이를 도메인 {@code SurveyResponse.of(...)}로 넘긴다.
 */
public record SubmitSurveyCommand(
        Long userId,
        List<AvoidanceFlag> avoidances,
        List<SkinConcern> concerns
) {
}
