package com.seoulection.configuration.security;

import com.seoulection.common.response.ApiResponse;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

/**
 * 필터 구역에서 오류 응답을 {@code ApiResponse} 형식으로 직접 써 넣는다.
 *
 * <p><b>왜 이런 게 따로 필요한가:</b> Security 필터는 {@code DispatcherServlet}보다 앞이라
 * 여기서 발생한 오류는 {@code GlobalExceptionHandler}({@code @RestControllerAdvice})에 닿지 않는다.
 * 컨트롤러 구역과 <b>똑같은 응답 형식</b>을 내려면 필터가 직접 써야 하고, 그 일을 하는 곳이 둘
 * ({@link ApiResponseAuthenticationEntryPoint}, {@link JwtAuthenticationFilter})이라 여기로 모은다.
 */
@Component
@RequiredArgsConstructor
public class ApiResponseErrorWriter {

    private final ObjectMapper objectMapper; // Jackson 3 — tools.jackson.*

    public void write(HttpServletResponse response, HttpStatus status, String code, String message)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getOutputStream(), ApiResponse.fail(code, message));
    }
}
