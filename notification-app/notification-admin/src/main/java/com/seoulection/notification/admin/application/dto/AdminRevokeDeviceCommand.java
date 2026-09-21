package com.seoulection.notification.admin.application.dto;

/**
 * 운영자가 특정 사용자의 기기 토큰을 해제한다.
 *
 * @param userId 🔴 토큰만으로 지우지 않는다 — 소유자를 함께 받아 오타로 남의 기기를 지우지 않게 한다
 */
public record AdminRevokeDeviceCommand(String operator, Long userId, String deviceToken) {
}
