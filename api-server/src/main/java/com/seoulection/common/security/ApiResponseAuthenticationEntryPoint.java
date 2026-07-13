package com.seoulection.common.security;

import com.seoulection.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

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
 * <b>똑같은 본문</b>을 내야 한다. 401을 만드는 곳이 두 군데가 됐으므로, 둘이 어긋나면
 * 클라이언트 입장에선 "같은 401인데 어떨 땐 파싱되고 어떨 땐 안 되는" API가 된다.
 */
@Component
public class ApiResponseAuthenticationEntryPoint implements AuthenticationEntryPoint {

    /** 실패 사유(서명 불일치/만료/취소/형식 오류)를 구분하지 않는 단일 메시지. FR-004/SC-003. */
    private static final String MESSAGE = "로그인이 필요합니다.";

    private final ObjectMapper objectMapper; // Jackson 3 — tools.jackson.* (com.fasterxml가 아니다)

    public ApiResponseAuthenticationEntryPoint(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        // Spring Security 기본값은 WWW-Authenticate에 error_description="Jwt expired at ..." 같은
        // 상세를 실어 보낸다. 본문만 통일하고 이걸 두면 실패 사유가 헤더로 샌다(SC-003).
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");

        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getOutputStream(),
                ApiResponse.fail("UNAUTHENTICATED", MESSAGE));
    }
}
