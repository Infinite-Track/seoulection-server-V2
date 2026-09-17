package com.seoulection.notification.adapter.in.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 기기 해제 요청. ⚠️ 검증 애너테이션은 {@code jakarta.*} 다(likely-mistakes #3).
 * 검증 실패 → 400 {@code INVALID_INPUT} 은 공통 {@code CommonWebExceptionHandler} 가 처리한다(#2).
 */
public record DeviceUnregisterRequest(
        @NotBlank(message = "기기 토큰이 필요합니다.")
        @Size(max = 512, message = "기기 토큰이 너무 깁니다.")
        String deviceToken
) {
}
