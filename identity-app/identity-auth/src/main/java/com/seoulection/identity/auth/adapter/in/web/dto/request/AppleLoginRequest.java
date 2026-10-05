package com.seoulection.identity.auth.adapter.in.web.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;

/**
 * 애플 로그인 요청 — iOS 앱이 Sign in with Apple 로 받은 <b>ID 토큰</b>을 그대로 보낸다.
 *
 * <p>가입 정보 두 개의 규칙은 {@link GoogleLoginRequest} 와 같다: 재방문자는 보내지 않고, 신규인데 없으면
 * 서버가 {@code SIGNUP_INFO_REQUIRED}(400)로 알려준다. 그래서 {@code ageOver14} 에 {@code @NotNull} 을 일부러 달지 않는다.
 */
public record AppleLoginRequest(
        @NotBlank(message = "An ID token is required.")
        String idToken,

        @AssertTrue(message = "You must be 14 or older to sign up.")
        Boolean ageOver14,

        Integer birthYear
) {
}
