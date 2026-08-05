package com.seoulection.user.presentation.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 구글 로그인 요청 — 프론트가 구글에서 받은 <b>ID 토큰</b>을 그대로 보낸다.
 *
 * @param ageOver14 ⚠️ {@code Boolean}(래퍼)이고 {@code @NotNull}을 함께 건다.
 *                  {@code @AssertTrue}만 붙이면 <b>필드를 아예 빼고 보낸 요청이 통과한다</b>
 *                  (Bean Validation 규약상 null은 항상 valid). primitive면 누락이 조용히 false가 되어
 *                  "안 보냄"과 "거부함"을 구분할 수 없다.
 */
public record GoogleLoginRequest(
        @NotBlank(message = "ID 토큰이 필요합니다.")
        String idToken,

        @NotNull(message = "만 14세 이상 확인이 필요합니다.")
        @AssertTrue(message = "만 14세 이상만 가입할 수 있습니다.")
        Boolean ageOver14,

        @NotNull(message = "출생연도를 입력해 주세요.")
        Integer birthYear
) {
}
