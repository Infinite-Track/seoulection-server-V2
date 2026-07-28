package com.seoulection.product.application.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.UUID;

public record RecommendationBatchRequest(
        String category,
        @JsonProperty("batch_id")
        UUID batchId
) {
}
