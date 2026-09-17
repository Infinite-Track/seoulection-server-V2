package com.seoulection.identity.auth.adapter.in.web.dto.request;

import jakarta.validation.constraints.NotBlank;

/**
 * 비밀번호 변경 요청.
 *
 * <p>{@code currentPassword}를 다시 받는다 — 액세스 토큰만으로 바꾸게 하면 잠깐 열어둔 화면을
 * 만진 사람이 계정을 통째로 빼앗을 수 있다.
 */
public record ChangePasswordRequest(
        @NotBlank(message = "Please enter your current password.")
        String currentPassword,

        @NotBlank(message = "Please enter a new password.")
        String newPassword
) {
}
