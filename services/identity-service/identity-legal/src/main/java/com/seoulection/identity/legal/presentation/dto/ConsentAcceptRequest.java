package com.seoulection.identity.legal.presentation.dto;

import com.seoulection.identity.legal.domain.ConsentType;
import jakarta.validation.constraints.NotEmpty;

import java.util.Set;

public record ConsentAcceptRequest(
        @NotEmpty(message = "Please select at least one consent item.")
        Set<ConsentType> items
) {
}
