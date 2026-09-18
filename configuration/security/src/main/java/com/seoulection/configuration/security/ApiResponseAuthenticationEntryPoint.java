package com.seoulection.configuration.security;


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
 * 인증 실패 시 401 응답을 <b>{@code ApiResponse} 형식으로</b> 직접 써 넣는다.
 *
 * <p><b>왜 이게 필요한가:</b> Security 필터체인은 {@code DispatcherServlet}보다 <b>앞</b>에 있다.
 * 필터가 인증 실패로 요청을 되돌리면 컨트롤러에 도달하지 못하므로,
 * 컨트롤러를 감싸는 그물인 {@code @RestControllerAdvice}({@code GlobalExceptionHandler})는 개입할 수 없다.
 * 이걸 두지 않으면 상태코드는 401로 맞지만 <b>본문이 Boot 기본 에러 JSON</b>으로 나가 응답 규약이 깨진다.
 * (상태코드만 단언하는 테스트는 이 깨짐을 못 잡는다.)
 *
 * <p>따라서 이 클래스는 {@code GlobalExceptionHandler.handleUnauthenticated()}와
 * <b>똑같은 본문</b>을 내야 한다.
 */
@Component
@RequiredArgsConstructor
public class ApiResponseAuthenticationEntryPoint implements AuthenticationEntryPoint {

    /** 실패 사유(서명 불일치/만료/취소/형식 오류)를 구분하지 않는 단일 메시지. FR-004/SC-003. */
    private static final String MESSAGE = "Please log in.";

    private final ApiResponseErrorWriter errorWriter;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        // Spring Security 기본값은 WWW-Authenticate에 error_description="Jwt expired at ..." 같은
        // 상세를 실어 보낸다. 본문만 통일하고 이걸 두면 실패 사유가 헤더로 샌다(SC-003).
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");

        // 토큰이 틀린 게 아니라 '검증을 못 한' 경우(저장소 장애)는 401이 아니라 503이다.
        // 401을 주면 클라이언트가 로그인 만료로 오해해 갱신을 시도하고, 그것도 실패해
        // 사용자를 로그아웃시켜 버린다 — Redis가 잠깐 죽은 것뿐인데 전 사용자가 튕겨나간다.
        if (Boolean.TRUE.equals(request.getAttribute(JwtAuthenticationFilter.STORE_UNAVAILABLE_ATTRIBUTE))) {
            errorWriter.write(response, HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "Something went wrong. Please try again shortly.");
            return;
        }

        errorWriter.write(response, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", MESSAGE);
    }
}
