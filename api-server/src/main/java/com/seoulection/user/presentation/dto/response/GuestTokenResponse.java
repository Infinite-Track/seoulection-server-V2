package com.seoulection.user.presentation.dto.response;

import com.seoulection.user.domain.vo.IssuedToken;

import java.time.Instant;

/**
 * 게스트 진입 응답 — <b>액세스 토큰 하나뿐</b>이다.
 *
 * <p>{@code LoginResponse}와 달리 {@code refreshToken}이 없다. 이건 누락이 아니라 계약이다:
 * 게스트 토큰은 갱신되지 않으며, {@code expiresAt} 이후에는 다시 이 엔드포인트를 불러
 * <b>새 게스트</b>로 시작하는 수밖에 없다(이전 설문·리포트는 따라오지 않는다).
 *
 * <p>{@code expiresAt}을 내려 주는 이유: 프론트가 만료 전에 회원가입을 유도할 수 있어야 한다.
 * 만료된 뒤에 가입하면 그때까지의 설문·분석 결과가 계정에 붙지 않는다.
 */
public record GuestTokenResponse(String accessToken, Instant expiresAt) {

    public static GuestTokenResponse from(IssuedToken token) {
        return new GuestTokenResponse(token.value(), token.expiresAt());
    }
}
