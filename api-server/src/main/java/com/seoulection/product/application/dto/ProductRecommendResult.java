package com.seoulection.product.application.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record ProductRecommendResult(
        @JsonProperty("user_id")
        Long userId,
        String algorithm,
        List<ProductRecommendationBatchResult> batches
) {
}
