package com.seoulection.gateway;

import com.seoulection.common.response.ApiResponse;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

/**
 * 게이트웨이가 <b>스스로 만드는</b> 오류 응답을 다른 서비스와 같은 형식으로 써 넣는다(FR-003).
 *
 * <p>대상은 셋이다: 인증 실패(401) · 라우트 없음(404) · 하류 도달 실패(503).
 * 이걸 두지 않으면 하류를 거친 응답만 {@code ApiResponse} 이고 게이트웨이가 만든 것만
 * Boot 기본 에러 JSON 이라, 클라이언트가 <b>같은 API 에서 두 가지 오류 형식</b>을 받게 된다.
 *
 * <p>⚠️ {@code ObjectMapper} 는 <b>Jackson 3</b>({@code tools.jackson.*}) 다 —
 * {@code com.fasterxml.jackson.databind.ObjectMapper} 가 아니다(likely-mistakes #4b).
 */
@Component
@RequiredArgsConstructor
public class GatewayErrorWriter {

    private final ObjectMapper objectMapper;

    public void write(HttpServletResponse response, HttpStatus status, String code, String message)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getOutputStream(), ApiResponse.fail(code, message));
    }
}
