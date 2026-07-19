package com.seoulection.survey.presentation.dto.request;

import com.seoulection.survey.domain.enums.AvoidanceFlag;
import com.seoulection.survey.domain.enums.SkinConcern;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * 설문 제출 요청 본문.
 *
 * <p>두 필드는 <b>필수(null 금지)이되 빈 배열은 허용</b>이다 → {@code @NotNull}만 붙이고 {@code @NotEmpty}는 쓰지 않는다.
 * 목록 밖 값(예: {@code "FOO"})은 enum 타입이라 Jackson 역직렬화 단계에서
 * {@code HttpMessageNotReadableException}으로 걸린다(전역 핸들러가 400).
 */
public record SurveySubmitRequest(
        @NotNull List<AvoidanceFlag> avoidances,
        @NotNull List<SkinConcern> concerns
) {
}
