package com.seoulection.product.application.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.UUID;

public record ProductRecommendationBatchResult(
        String category,
        @JsonProperty("batch_id")
        UUID batchId,
        List<ProductScoreResult> results
) {
}
