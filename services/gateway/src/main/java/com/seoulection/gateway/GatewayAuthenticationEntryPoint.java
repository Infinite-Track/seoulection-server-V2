package com.seoulection.gateway;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 게이트웨이의 401 응답. <b>하류 서비스의 401 과 한 글자도 달라선 안 된다</b>(INV-4).
 *
 * <p>기준 응답(baseline/responses/unauth_user_me.body.json)이 계약이다:
 * {@code {"success":false,"data":null,"error":{"code":"UNAUTHENTICATED","message":"Please log in."}}}
 *
 * <p>🔴 실패 사유(서명 불일치·만료·형식 오류)를 <b>구분해서 알려주지 않는다</b>(FR-004/SC-003).
 * 구분해 주면 공격자에게 "토큰은 맞는데 만료됐다" 같은 정보를 준다.
 */
@Component
@RequiredArgsConstructor
public class GatewayAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private static final String MESSAGE = "Please log in.";

    private final GatewayErrorWriter errorWriter;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        // 🔴 Spring Security 기본값은 WWW-Authenticate 에 error_description="Jwt expired at ..." 를 싣는다.
        //    본문만 통일하고 이걸 두면 **실패 사유가 헤더로 샌다**(likely-mistakes #12, T022).
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        errorWriter.write(response, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", MESSAGE);
    }
}
