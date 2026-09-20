package com.seoulection.notification.admin.application.dto;

import com.seoulection.notification.domain.model.DevicePlatform;

/**
 * 운영자가 특정 사용자에게 기기 토큰을 붙인다.
 *
 * @param operator 요청한 운영자 식별자 — 감사 로그에 남는다
 */
public record AdminRegisterDeviceCommand(String operator, Long userId, String deviceToken, DevicePlatform platform) {
}
