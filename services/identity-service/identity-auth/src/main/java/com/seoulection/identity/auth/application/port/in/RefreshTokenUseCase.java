package com.seoulection.identity.auth.application.port.in;

import com.seoulection.identity.auth.domain.model.TokenPair;

/** 리프레시 토큰 회전. 같은 토큰의 동시 요청 중 정확히 하나만 성공한다. */
public interface RefreshTokenUseCase {

    TokenPair refresh(String refreshToken);
}
