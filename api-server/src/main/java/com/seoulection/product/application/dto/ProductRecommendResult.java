package com.seoulection.product.application.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.UUID;

public record ProductRecommendResult(
        @JsonProperty("batch_id")
        UUID batchId,
        @JsonProperty("user_id")
        Long userId,
        List<ProductScoreResult> results
) {
}
