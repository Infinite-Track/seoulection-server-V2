package com.seoulection.user.presentation.dto.request;

import jakarta.validation.constraints.NotBlank;

public record UpdateNicknameRequest(
        @NotBlank(message = "닉네임을 입력해 주세요.")
        String nickname
) {
}
