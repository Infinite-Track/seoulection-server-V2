package com.seoulection.product.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.product.application.dto.ProductRecommendResult;

import java.util.List;
import java.util.UUID;

public record ProductRecommendResponse(
        @JsonProperty("batch_id")
        UUID batchId,
        @JsonProperty("user_id")
        Long userId,
        List<ProductScoreResponse> results
) {
    public static ProductRecommendResponse from(ProductRecommendResult result) {
        return new ProductRecommendResponse(
                result.batchId(),
                result.userId(),
                result.results().stream()
                        .map(ProductScoreResponse::from)
                        .toList()
        );
    }
}
