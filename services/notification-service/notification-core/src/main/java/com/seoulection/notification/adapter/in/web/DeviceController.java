package com.seoulection.notification.adapter.in.web;

import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.notification.application.port.in.RegisterDeviceUseCase;
import com.seoulection.notification.application.port.in.UnregisterDeviceUseCase;
import com.seoulection.notification.domain.model.DevicePlatform;
import com.seoulection.notification.adapter.in.web.dto.DeviceRegisterRequest;
import com.seoulection.notification.adapter.in.web.dto.DeviceUnregisterRequest;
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

    private final RegisterDeviceUseCase registerDevice;
    private final UnregisterDeviceUseCase unregisterDevice;

    /**
     * ⚠️ 멱등이다. 같은 기기 토큰을 다시 보내도 새 등록이 생기지 않고 되살아난다 —
     * 앱을 지웠다 다시 깔면 같은 토큰이 올 수 있다.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void register(@AuthenticationPrincipal AuthenticatedUser user,
                         @Valid @RequestBody DeviceRegisterRequest request) {
        registerDevice.registerDevice(user.userId(), request.deviceToken(),
                DevicePlatform.valueOf(request.platform()));
    }

    /**
     * 기기 해제(로그아웃·알림 끄기). 이후 이 기기로는 발송하지 않는다.
     *
     * <p>🔴 <b>언제나 204 다</b> — 없는 토큰·남의 토큰·이미 해제된 토큰도 204. 결과를 다르게 주면
     * "이 토큰이 누군가에게 등록돼 있다"는 사실이 새어나간다. 해제는 본인 소유 등록에만 일어난다.
     *
     * <p>⚠️ 토큰을 경로가 아니라 본문으로 받는다 — 기기 토큰은 길고 URL 에 쓸 수 없는 문자를 포함할 수 있으며,
     * 경로에 두면 접근 로그에 그대로 남는다.
     */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unregister(@AuthenticationPrincipal AuthenticatedUser user,
                           @Valid @RequestBody DeviceUnregisterRequest request) {
        unregisterDevice.unregisterDevice(user.userId(), request.deviceToken());
    }
}
