package com.seoulection.recommendation.presentation.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record RecommendationFeedbackRequest(
        @NotNull(message = "Please give the recommendation a score.")
        @DecimalMin(value = "0.0", message = "The score must be 0 or higher.")
        @DecimalMax(value = "5.0", message = "The score must be 5 or lower.")
        BigDecimal score
) {
}
