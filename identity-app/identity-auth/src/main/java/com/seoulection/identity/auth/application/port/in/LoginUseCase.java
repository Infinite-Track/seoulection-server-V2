package com.seoulection.identity.auth.application.port.in;

import com.seoulection.identity.auth.application.dto.command.LoginCommand;
import com.seoulection.identity.auth.application.dto.result.LoginResult;

/** 이메일·비밀번호 로그인 → 토큰 쌍. 이메일 없음·비밀번호 불일치를 구분해 알리지 않는다. */
public interface LoginUseCase {

    LoginResult login(LoginCommand command);
}
