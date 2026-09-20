package com.seoulection.identity.auth.adapter.in.web.dto.request;

import jakarta.validation.constraints.NotBlank;

/**
 * 로그아웃 요청. 리프레시 토큰은 본문으로, <b>액세스 토큰은 {@code Authorization} 헤더로</b> 온다 —
 * 블랙리스트에 올릴 대상이 바로 그 헤더의 토큰이라 로그아웃은 보호 엔드포인트다.
 */
public record LogoutRequest(
        @NotBlank(message = "A refresh token is required.")
        String refreshToken
) {
}
