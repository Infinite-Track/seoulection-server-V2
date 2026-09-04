package com.seoulection.notification.config;

import com.seoulection.common.ApiResponse;
import com.seoulection.notification.presentation.NotificationNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 이 서비스가 소유한 예외의 응답 매핑.
 *
 * <p>도메인 무관 처리(검증 실패·파싱 오류·catch-all)는 {@code platform/web} 의
 * {@code CommonExceptionHandler} 가 한다 — 여기 중복으로 두면 형식이 갈린다.
 */
@RestControllerAdvice
public class NotificationExceptionAdvice {

    @ExceptionHandler(NotificationNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotFound(NotificationNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiResponse.fail("NOTIFICATION_NOT_FOUND", "알림을 찾을 수 없습니다."));
    }
}
