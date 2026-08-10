package com.seoulection.user.presentation.dto.request;

import jakarta.validation.constraints.NotBlank;

public record UpdateNicknameRequest(
        @NotBlank(message = "Please enter a nickname.")
        String nickname
) {
}
