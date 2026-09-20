package com.seoulection.identity.auth.adapter.in.web.dto.response;

import com.seoulection.identity.auth.domain.model.TokenPair;

import java.time.Instant;

/**
 * 토큰 갱신 응답 — 새 액세스 토큰과 <b>새 리프레시 토큰</b>(회전).
 * 갱신에 쓴 이전 리프레시 토큰은 이미 죽었으므로, 클라이언트는 반드시 이걸로 교체해야 한다.
 */
public record TokenResponse(
        String accessToken,
        String refreshToken,
        Instant accessTokenExpiresAt
) {

    public static TokenResponse from(TokenPair tokens) {
        return new TokenResponse(
                tokens.accessToken().value(),
                tokens.refreshToken().value(),
                tokens.accessToken().expiresAt());
    }
}
