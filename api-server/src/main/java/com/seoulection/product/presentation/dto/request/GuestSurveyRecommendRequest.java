package com.seoulection.product.presentation.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * 비회원 "설문만" 추천 요청 본문. {@code SurveySubmitRequest}와 같은 모양(avoidances 전용 필드 +
 * answers 제네릭 배열)이다 — 여기 실린 답은 <b>저장되지 않고</b> 이 요청 안에서만 계산에 쓰인다.
 */
public record GuestSurveyRecommendRequest(
        @NotNull List<String> avoidances,
        @NotNull List<@Valid AnswerInput> answers,
        Integer limit,
        String algorithm,
        String category
) {

    public record AnswerInput(
            @NotBlank String questionKey,
            @NotNull List<String> codes
    ) {
    }
}
