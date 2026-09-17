package com.seoulection.notification.admin.adapter.in.web.dto;

import com.seoulection.notification.domain.model.DeviceRegistration;

/** ⚠️ 기기 토큰은 되돌려주지 않는다 — 요청자가 이미 알고 있고, 응답 로그에 남길 이유가 없다. */
public record AdminDeviceResponse(Long registrationId, Long userId, String platform) {

    public static AdminDeviceResponse from(DeviceRegistration registration) {
        return new AdminDeviceResponse(registration.id(), registration.userId(), registration.platform().name());
    }
}
