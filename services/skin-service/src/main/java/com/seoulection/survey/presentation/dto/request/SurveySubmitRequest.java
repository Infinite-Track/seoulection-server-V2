package com.seoulection.survey.presentation.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * 설문 제출 요청 본문.
 *
 * <p>{@code avoidances}는 <b>필수(null 금지)이되 빈 배열은 허용</b>이다 → {@code @NotNull}만 붙이고
 * {@code @NotEmpty}는 쓰지 않는다. {@code answers}도 마찬가지 — 문항 중 일부만 답했거나 하나도 안 답했어도
 * 빈 배열로 제출 가능하다.
 *
 * <p>⚠️ 원소가 enum이던 시절엔 목록 밖 값({@code "FOO"})이 <b>Jackson 역직렬화</b>에서 걸렸다. 선택지가 DB로
 * 내려가면서 타입은 {@code String}이 되었고 그 방어선은 사라졌다 — 이제
 * {@code SurveyOptionCatalog.normalize}가 {@code IllegalArgumentException}으로 막고 전역 핸들러가 400으로 바꾼다.
 * 응답(400 {@code INVALID_INPUT})은 같지만 <b>걸리는 지점이 다르다.</b>
 */
public record SurveySubmitRequest(
        @NotNull List<String> avoidances,
        @NotNull List<@Valid AnswerInput> answers
) {

    public record AnswerInput(
            @NotBlank String questionKey,
            @NotNull List<String> codes
    ) {
    }
}
