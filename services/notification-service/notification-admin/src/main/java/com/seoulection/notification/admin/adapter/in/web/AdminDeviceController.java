package com.seoulection.notification.admin.adapter.in.web;

import com.seoulection.common.response.ApiResponse;
import com.seoulection.notification.admin.adapter.in.web.dto.AdminDeviceRegisterRequest;
import com.seoulection.notification.admin.adapter.in.web.dto.AdminDeviceResponse;
import com.seoulection.notification.admin.adapter.in.web.dto.AdminDeviceRevokeRequest;
import com.seoulection.notification.admin.application.dto.AdminRegisterDeviceCommand;
import com.seoulection.notification.admin.application.dto.AdminRevokeDeviceCommand;
import com.seoulection.notification.admin.application.port.in.AdminRegisterDeviceUseCase;
import com.seoulection.notification.admin.application.port.in.AdminRevokeDeviceUseCase;
import com.seoulection.notification.domain.model.DevicePlatform;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * 운영자의 기기 토큰 강제 생성·해제. 호출자는 백오피스(seoulection-admin)다.
 *
 * <p>🔴 <b>사용자 인증을 보지 않는다.</b> 이 경로는 {@code ServiceKeyFilter} 가 {@code X-Service-Key} 로 잠그고
 * (NotificationSecurityConfig), 게이트웨이는 {@code /internal} 을 라우팅하지 않는다. 키가 곧 전권이다.
 *
 * <p>⚠️ 운영자 식별자({@value #OPERATOR_HEADER})는 필수다 — 서비스 키는 "어느 운영자인가"를 담지 않으므로
 * 이 헤더가 감사 로그의 유일한 출처다. {@code @RequestHeader} 의 필수 검사를 쓰지 않는 이유: 누락 예외
 * ({@code MissingRequestHeaderException})를 공통 핸들러가 몰라 catch-all 500 으로 샌다(#32).
 */
@RestController
@RequestMapping("/internal/v1/admin/notifications/devices")
@RequiredArgsConstructor
public class AdminDeviceController {

    static final String OPERATOR_HEADER = "X-Admin-Operator";

    private final AdminRegisterDeviceUseCase registerDevice;
    private final AdminRevokeDeviceUseCase revokeDevice;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AdminDeviceResponse> register(
            @RequestHeader(name = OPERATOR_HEADER, required = false) String operator,
            @Valid @RequestBody AdminDeviceRegisterRequest request) {
        var registered = registerDevice.register(new AdminRegisterDeviceCommand(
                requireOperator(operator), request.userId(), request.deviceToken(),
                DevicePlatform.valueOf(request.platform())));
        return ApiResponse.ok(AdminDeviceResponse.from(registered));
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@RequestHeader(name = OPERATOR_HEADER, required = false) String operator,
                       @Valid @RequestBody AdminDeviceRevokeRequest request) {
        boolean revoked = revokeDevice.revoke(new AdminRevokeDeviceCommand(
                requireOperator(operator), request.userId(), request.deviceToken()));
        if (!revoked) {
            throw new AdminDeviceNotFoundException(request.userId());
        }
    }

    /**
     * 공백·누락·100자 초과는 400 INVALID_INPUT(IllegalArgumentException → 공통 핸들러).
     * 🔴 제어 문자(줄바꿈 등)도 거부한다 — 그대로 로그에 쓰면 가짜 감사 줄을 끼워 넣을 수 있다.
     */
    private static String requireOperator(String operator) {
        if (operator == null || operator.isBlank() || operator.length() > 100
                || operator.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("운영자 식별자(" + OPERATOR_HEADER + ")가 필요합니다.");
        }
        return operator.strip();
    }
}
