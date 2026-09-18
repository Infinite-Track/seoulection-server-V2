package com.seoulection.identity.auth.application.port.in;

import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.identity.auth.application.dto.command.ChangePasswordCommand;
import com.seoulection.identity.auth.domain.model.TokenPair;

/** 비밀번호 변경 — 현재 비밀번호 재확인 후, 다른 기기 세션을 전부 끊고 요청 기기에 새 토큰 쌍을 준다. */
public interface ChangePasswordUseCase {

    TokenPair changePassword(AuthenticatedUser user, ChangePasswordCommand command);
}
