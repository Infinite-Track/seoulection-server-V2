package com.seoulection.notification.application.port.in;

import com.seoulection.notification.domain.model.DevicePlatform;
import com.seoulection.notification.domain.model.DeviceRegistration;

/** 기기 등록 — 푸시가 도달할 주소를 받는다. ⚠️ 멱등이다(같은 토큰이 다시 오면 되살린다). */
public interface RegisterDeviceUseCase {

    DeviceRegistration registerDevice(Long userId, String deviceToken, DevicePlatform platform);
}
