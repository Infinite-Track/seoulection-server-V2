package com.seoulection.notification.config;

import com.seoulection.common.response.ApiResponse;
import com.seoulection.common.exception.CommonWebExceptionHandler;
import com.seoulection.notification.presentation.NotificationNotFoundException;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 이 서비스가 소유한 예외의 응답 매핑.
 *
 * <p>도메인 무관 처리(검증 실패·파싱 오류·catch-all)는 {@code platform/web} 의
 * {@code com.seoulection.common.exception.GlobalExceptionHandler} 가 한다 — 여기 중복으로 두면 형식이 갈린다.
 */
@Order(0) // 공통 catch-all보다 서비스의 구체적인 예외 처리를 우선한다.
@RestControllerAdvice
public class NotificationExceptionAdvice extends CommonWebExceptionHandler {

    @ExceptionHandler(NotificationNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotFound(NotificationNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiResponse.fail("NOTIFICATION_NOT_FOUND", "알림을 찾을 수 없습니다."));
    }
}
