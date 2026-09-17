package com.seoulection.identity.auth.adapter.in.web.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record SignUpRequest(
        @NotBlank(message = "Please enter your email.")
        @Email(message = "That email address isn't valid.")
        String email,

        @NotBlank(message = "Please enter a password.")
        String password,

        @NotBlank(message = "Please enter a nickname.")
        String nickname,

        /**
         * 만 14세 이상 자기신고. 실제 나이를 <b>검증하지 않는다</b>(본인인증 미도입) —
         * "확인받았다"는 사실을 남기기 위한 항목이다. 저장은 시각으로 남는다({@code users.age_confirmed_at}).
         *
         * <p>⚠️ {@code @AssertTrue}만 붙이면 안 된다. Bean Validation 규약상 <b>null은 항상 valid</b>라
         * 이 필드를 아예 빼고 보낸 요청이 그대로 통과한다. {@code @NotNull}이 반드시 함께 있어야 한다.
         *
         * <p>⚠️ primitive {@code boolean}이 아니라 래퍼 {@code Boolean}인 이유도 같다 —
         * primitive면 누락이 조용히 {@code false}가 되어 "안 보냄"과 "거부함"을 구분할 수 없다.
         */
        @NotNull(message = "Please confirm that you are 14 or older.")
        @AssertTrue(message = "You must be 14 or older to sign up.")
        Boolean ageOver14,

        /**
         * 출생연도 자기신고. 용도는 연령대 통계이며 <b>월·일은 받지 않는다</b>(목적에 필요한 최소한만 수집).
         *
         * <p>⚠️ 래퍼 {@code Integer}인 이유는 {@code ageOver14}와 같다 — primitive면 필드 누락이 조용히
         * {@code 0}이 되어 "안 보냄"과 "0을 보냄"을 구분할 수 없다. {@code @NotNull}이 반드시 함께 있어야 한다.
         *
         * <p>상한({@code 올해 - 14})은 여기서 걸지 않는다. {@code @Max}는 컴파일 상수만 받아서
         * 하드코딩하면 해가 바뀌는 순간 틀려지기 때문이다. 상한 검증은 {@code SignUpCommand}가 매번 계산해서 한다.
         */
        @NotNull(message = "Please enter your birth year.")
        @Min(value = 1900, message = "Please enter a valid birth year.")
        Integer birthYear
) {
}
