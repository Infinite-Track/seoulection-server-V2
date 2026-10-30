package com.seoulection.gateway.adapter.in.web;

import com.seoulection.common.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 게이트웨이가 <b>스스로</b> 만드는 오류를 {@code ApiResponse} 형식으로 바꾼다(FR-003, T021).
 *
 * <p>⚠️ {@code common/web} 의 {@code GlobalExceptionHandler} 를 여기서 쓰지 않는다 —
 * 그쪽은 검증 실패·파트 누락처럼 <b>본문을 받는 API</b> 를 전제하는데 게이트웨이는 그런 API 가 없다.
 * 공유되는 것은 핸들러가 아니라 <b>응답 형식 계약</b>이다(likely-mistakes #34).
 *
 * <p>🔴 {@code @Order(LOWEST_PRECEDENCE)} 를 빼지 말 것 — 여기 catch-all 이 있어서,
 * 이 advice 가 먼저 잡으면 상태코드를 가진 예외까지 전부 500 이 된다(likely-mistakes #32).
 */
@Slf4j
@Order(Ordered.LOWEST_PRECEDENCE)
@RestControllerAdvice
@RequiredArgsConstructor
public class GatewayExceptionAdvice {

    /**
     * 어떤 라우트에도 걸리지 않은 경로.
     *
     * <p>⚠️ 기준 응답과의 관계에 주의: <b>토큰이 없으면 여기까지 오지 않는다</b> —
     * {@code anyRequest().authenticated()} 가 먼저 401 을 낸다. 그게 분리 이전의 동작이고
     * 기준 응답({@code err_not_found} = 401)이 그것을 고정한다.
     * 여기 오는 것은 <b>유효한 토큰으로 없는 경로를 부른 경우</b>뿐이다.
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNoRoute(NoResourceFoundException e) {
        log.debug("라우트 없음: {}", e.getResourcePath());
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiResponse.fail("NOT_FOUND", "We couldn't find what you're looking for."));
    }

    /**
     * 하류 서비스에 닿지 못했다(연결 거부·타임아웃).
     *
     * <p>🔴 이걸 500 으로 내리지 말 것 — 게이트웨이가 고장난 것이 아니라 <b>하류가 없는 것</b>이고,
     * 503 이어야 클라이언트가 "잠시 후 다시"를 판단할 수 있다.
     *
     * <p>⚠️ <b>{@code IOException} 을 잡으면 안 잡힌다.</b> 프록시가 던지는 것은
     * {@code ResourceAccessException} 이고, 그것은 {@code IOException} 을 <b>감싼</b>
     * {@code RuntimeException} 이라 상속 관계가 없다. 실제로 그렇게 써서 연결 거부가
     * catch-all 로 새어 500 이 나갔다(2026-09-03, 스택을 띄워서야 드러났다).
     */
    @ExceptionHandler(ResourceAccessException.class)
    public ResponseEntity<ApiResponse<Void>> handleDownstreamUnreachable(ResourceAccessException e) {
        // 하류가 응답을 늦게 준 것(spring.http.clients.read-timeout)은 504 로 가른다 — 503(닿지 못함)과 원인이 다르고,
        // 하류가 이미 처리했을 수 있어 클라이언트가 POST 를 그대로 재시도하면 안 된다.
        if (isTimeout(e)) {
            log.warn("하류 서비스 응답 시간 초과: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT)
                    .body(ApiResponse.fail("GATEWAY_TIMEOUT",
                            "This is taking longer than expected. Please try again shortly."));
        }
        log.error("하류 서비스 도달 실패", e);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiResponse.fail("SERVICE_UNAVAILABLE",
                        "Something went wrong. Please try again shortly."));
    }

    /** 연결 시도 시간 초과({@code connect-timeout})는 "닿지 못함"이라 503 쪽에 둔다 — 응답 대기 초과만 504 다. */
    private static boolean isTimeout(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof java.net.http.HttpConnectTimeoutException) {
                return false;
            }
            if (t instanceof java.net.SocketTimeoutException || t instanceof java.net.http.HttpTimeoutException) {
                return !(t.getMessage() != null && t.getMessage().toLowerCase().contains("connect"));
            }
        }
        return false;
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception e) {
        log.error("게이트웨이 처리 중 예상치 못한 오류", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.fail("INTERNAL_ERROR", "Something went wrong."));
    }
}
