package com.seoulection.survey.application.dto.command;

import java.util.List;

/**
 * 설문 제출 유스케이스 입력. 컨트롤러가 웹 request를 이것으로 번역하며 {@code userId}(인증 주체)를 주입한다
 * (application은 웹 타입을 모른다).
 *
 * <p>답변은 선택지 {@code code} 문자열이다. <b>이 시점에는 아직 검증되지 않은 값</b>이며,
 * 서비스가 선택지 마스터 카탈로그로 정규화·검증한 뒤 도메인 엔티티로 넘긴다.
 *
 * <p>{@code avoidances}는 전용 필드로 남긴다(회피 문항은 이 변경과 무관해 계약을 건드리지 않는다).
 * 그 외 문항(Q1~Q7 등)은 {@code answers}에 문항 키·코드 쌍으로 담는다 — 문항이 늘어나도 이 커맨드
 * 타입은 바뀌지 않는다.
 */
public record SubmitSurveyCommand(
        Long userId,
        List<String> avoidances,
        List<AnswerInput> answers
) {

    public record AnswerInput(String questionKey, List<String> codes) {
    }
}
