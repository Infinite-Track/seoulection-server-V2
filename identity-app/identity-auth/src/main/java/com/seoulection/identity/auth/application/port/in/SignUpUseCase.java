package com.seoulection.identity.auth.application.port.in;

import com.seoulection.identity.auth.application.dto.command.SignUpCommand;
import com.seoulection.identity.auth.application.dto.result.UserResult;

/** 이메일 가입. 토큰은 주지 않는다(가입 후 로그인). 중복 이메일은 409. */
public interface SignUpUseCase {

    UserResult signUp(SignUpCommand command);
}
