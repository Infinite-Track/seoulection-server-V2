package com.seoulection.notification.presentation;

import com.seoulection.common.ApiResponse;
import com.seoulection.common.security.AuthenticatedUser;
import com.seoulection.notification.application.NotificationService;
import com.seoulection.notification.domain.entity.DevicePlatform;
import com.seoulection.notification.presentation.dto.DeviceRegisterRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** 기기 등록 — 푸시가 도달할 주소를 받는다. */
@RestController
@RequestMapping("/api/v1/notifications/devices")
@RequiredArgsConstructor
public class DeviceController {

    private final NotificationService notificationService;

    /**
     * ⚠️ 멱등이다. 같은 기기 토큰을 다시 보내도 새 등록이 생기지 않고 되살아난다 —
     * 앱을 지웠다 다시 깔면 같은 토큰이 올 수 있다.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void register(@AuthenticationPrincipal AuthenticatedUser user,
                         @Valid @RequestBody DeviceRegisterRequest request) {
        notificationService.registerDevice(user.userId(), request.deviceToken(),
                DevicePlatform.valueOf(request.platform()));
    }
}
