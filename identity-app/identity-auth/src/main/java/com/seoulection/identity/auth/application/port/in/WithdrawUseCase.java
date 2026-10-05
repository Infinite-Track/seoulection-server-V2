package com.seoulection.identity.auth.application.port.in;

import com.seoulection.configuration.security.AuthenticatedUser;

/** 회원 탈퇴 — soft-delete 후 모든 토큰 무효화(세대 증가). */
public interface WithdrawUseCase {

    void withdraw(AuthenticatedUser user);

    /**
     * 애플 계정이면 탈퇴 전에 애플 토큰을 폐기한다. 애플 계정이 아니면 코드는 무시된다.
     *
     * @param appleAuthorizationCode 탈퇴 직전 애플 재인증으로 받은 코드. 애플 계정인데 없으면 400.
     */
    void withdraw(AuthenticatedUser user, String appleAuthorizationCode);
}
