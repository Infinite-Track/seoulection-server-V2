package com.seoulection.notification.config;

import com.seoulection.common.response.ApiResponse;
import com.seoulection.configuration.web.CommonWebExceptionHandler;
import com.seoulection.notification.adapter.in.web.NotificationNotFoundException;
import com.seoulection.notification.admin.adapter.in.web.AdminDeviceNotFoundException;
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

    /**
     * 관리자 해제 대상 없음. ⚠️ admin 모듈에 advice 를 따로 두지 않는다 — 이 advice 가 상속한 catch-all 이
     * {@code @Order(0)} 로 먼저 잡아 500 이 된다(#34). 매핑은 조립 지점 한 곳에 모은다.
     */
    @ExceptionHandler(AdminDeviceNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleAdminDeviceNotFound(AdminDeviceNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiResponse.fail("DEVICE_NOT_FOUND", "해제할 기기 등록이 없습니다."));
    }
}
