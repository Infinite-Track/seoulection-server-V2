package com.seoulection.recommendation.presentation.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record RecommendationFeedbackRequest(
        @NotNull(message = "추천 피드백 점수를 입력해 주세요.")
        @DecimalMin(value = "0.0", message = "추천 피드백 점수는 0점 이상이어야 합니다.")
        @DecimalMax(value = "5.0", message = "추천 피드백 점수는 5점 이하여야 합니다.")
        BigDecimal score
) {
}
