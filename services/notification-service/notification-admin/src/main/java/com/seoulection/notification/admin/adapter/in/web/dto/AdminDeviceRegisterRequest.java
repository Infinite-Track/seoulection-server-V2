package com.seoulection.notification.admin.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 제약은 사용자 등록({@code DeviceRegisterRequest})과 같다 — 컬럼 길이(512)·플랫폼 문자열(enum 직접 수신 시 500, #2).
 */
public record AdminDeviceRegisterRequest(
        @NotNull(message = "사용자 ID가 필요합니다.")
        @Positive(message = "사용자 ID가 올바르지 않습니다.")
        Long userId,

        @NotBlank(message = "기기 토큰이 필요합니다.")
        @Size(max = 512, message = "기기 토큰이 너무 깁니다.")
        String deviceToken,

        @NotBlank(message = "플랫폼이 필요합니다.")
        @Pattern(regexp = "ANDROID|IOS|WEB", message = "지원하지 않는 플랫폼입니다.")
        String platform
) {
}
