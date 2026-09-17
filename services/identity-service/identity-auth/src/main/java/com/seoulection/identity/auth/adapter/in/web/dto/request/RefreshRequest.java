package com.seoulection.identity.auth.adapter.in.web.dto.request;

import jakarta.validation.constraints.NotBlank;

/** 토큰 갱신 요청. 리프레시 토큰은 본문으로 받는다(Authorization 헤더는 액세스 토큰 자리다). */
public record RefreshRequest(
        @NotBlank(message = "A refresh token is required.")
        String refreshToken
) {
}
