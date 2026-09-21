package com.seoulection.identity.auth.application.port.in;

import com.seoulection.configuration.security.AuthenticatedUser;

/** 로그아웃 — 리프레시 삭제 + 액세스 토큰 즉시 블랙리스트. 멱등. */
public interface LogoutUseCase {

    void logout(AuthenticatedUser user, String refreshToken);
}
