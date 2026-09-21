package com.seoulection.notification.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * ⚠️ 검증 애너테이션은 {@code jakarta.*} 다 — javax 는 컴파일조차 안 된다(likely-mistakes #3).
 *
 * @param platform ⚠️ 문자열로 받아 서비스에서 enum 으로 바꾼다. enum 으로 직접 받으면 모르는 값이
 *                 400 이 아니라 500 으로 샌다(역직렬화 실패가 검증보다 먼저다).
 */
public record DeviceRegisterRequest(
        // 컬럼 길이(device_token varchar(512))와 맞춘다. 없으면 긴 값이 DB 에서 터져 400 이 아니라 500 이 된다.
        @NotBlank(message = "기기 토큰이 필요합니다.")
        @Size(max = 512, message = "기기 토큰이 너무 깁니다.")
        String deviceToken,

        @NotBlank(message = "플랫폼이 필요합니다.")
        @Pattern(regexp = "ANDROID|IOS|WEB", message = "지원하지 않는 플랫폼입니다.")
        String platform
) {
}
