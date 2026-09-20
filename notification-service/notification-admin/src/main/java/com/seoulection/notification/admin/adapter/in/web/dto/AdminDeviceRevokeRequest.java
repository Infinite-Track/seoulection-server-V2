package com.seoulection.notification.admin.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record AdminDeviceRevokeRequest(
        @NotNull(message = "사용자 ID가 필요합니다.")
        @Positive(message = "사용자 ID가 올바르지 않습니다.")
        Long userId,

        @NotBlank(message = "기기 토큰이 필요합니다.")
        @Size(max = 512, message = "기기 토큰이 너무 깁니다.")
        String deviceToken
) {
}
