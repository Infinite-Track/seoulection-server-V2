package com.seoulection.identity.auth.application.port.in;

import com.seoulection.identity.auth.application.dto.command.SocialLoginCommand;
import com.seoulection.identity.auth.application.dto.result.LoginResult;

/** 애플 ID 토큰 로그인. 구글과 같이 가입과 로그인이 한 경로다(없으면 만든다). */
public interface AppleLoginUseCase {

    LoginResult loginWithApple(SocialLoginCommand command);
}
