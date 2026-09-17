package com.seoulection.identity.auth.application.port.in;

import com.seoulection.common.security.AuthenticatedUser;

/** 회원 탈퇴 — soft-delete 후 모든 토큰 무효화(세대 증가). */
public interface WithdrawUseCase {

    void withdraw(AuthenticatedUser user);
}
