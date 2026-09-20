package com.seoulection.identity.auth.adapter.in.web.dto.response;

import com.seoulection.identity.auth.application.dto.result.LoginResult;
import com.seoulection.identity.auth.domain.model.TokenPair;

import java.time.Instant;

/**
 * 로그인 응답(웹 계약) — 사용자 정보와 함께 토큰을 내려준다.
 *
 * <p>{@code refreshToken}의 만료 시각은 내보내지 않는다. 클라이언트가 알아야 할 것은
 * "액세스 토큰이 언제 만료되는가"(그때 갱신하면 되므로)뿐이고, 리프레시 만료는 갱신 실패로 알게 된다.
 */
public record LoginResponse(
        UserResponse user,
        String accessToken,
        String refreshToken,
        Instant accessTokenExpiresAt
) {

    public static LoginResponse from(LoginResult result) {
        TokenPair tokens = result.tokens();
        return new LoginResponse(
                UserResponse.from(result.user()),
                tokens.accessToken().value(),
                tokens.refreshToken().value(),
                tokens.accessToken().expiresAt());
    }
}
