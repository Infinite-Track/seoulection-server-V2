package com.seoulection.common.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * <b>인증은 됐지만 권한이 모자란</b> 요청에 403을 {@code ApiResponse} 형식으로 써 넣는다.
 *
 * <p><b>왜 401 핸들러({@link ApiResponseAuthenticationEntryPoint})만으로는 부족한가:</b>
 * 게스트 등급이 생기면서 "토큰은 유효한데 이 경로엔 못 들어간다"는 <b>새로운 실패 종류</b>가 생겼다.
 * 이건 인증 실패가 아니라 인가 실패라 {@code AuthenticationEntryPoint}가 아니라 이쪽이 처리한다.
 * 이걸 두지 않으면 상태코드는 403으로 맞지만 <b>본문이 Boot 기본 에러 JSON</b>으로 나가
 * 응답 규약이 깨진다 — {@code GlobalExceptionHandler}는 필터 구역에 닿지 못하기 때문이다.
 *
 * <p><b>401이 아니라 403인 것이 중요하다.</b> 401을 주면 클라이언트는 "로그인이 만료됐다"고 보고
 * 토큰 갱신을 시도한다. 갱신은 성공하는데(게스트 토큰은 멀쩡하다) 화면은 여전히 안 되는
 * 무한 루프에 빠진다. 403은 "다시 로그인해도 소용없다, 가입해야 한다"는 뜻이라 프론트가
 * 회원가입 유도로 분기할 수 있다.
 */
@Component
@RequiredArgsConstructor
public class ApiResponseAccessDeniedHandler implements AccessDeniedHandler {

    private final ApiResponseErrorWriter errorWriter;

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        errorWriter.write(response, HttpStatus.FORBIDDEN, "FORBIDDEN",
                "회원가입 후 이용할 수 있습니다.");
    }
}
