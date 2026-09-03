package com.seoulection.identity.auth.presentation.dto.request;

import jakarta.validation.constraints.NotBlank;

public record UpdateNicknameRequest(
        @NotBlank(message = "Please enter a nickname.")
        String nickname
) {
}
