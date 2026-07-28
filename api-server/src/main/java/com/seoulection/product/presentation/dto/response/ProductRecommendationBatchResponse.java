package com.seoulection.product.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.product.application.dto.ProductRecommendationBatchResult;

import java.util.List;
import java.util.UUID;

public record ProductRecommendationBatchResponse(
        String category,
        @JsonProperty("batch_id")
        UUID batchId,
        List<ProductScoreResponse> results
) {
    public static ProductRecommendationBatchResponse from(
            ProductRecommendationBatchResult result
    ) {
        return new ProductRecommendationBatchResponse(
                result.category(),
                result.batchId(),
                result.results().stream()
                        .map(ProductScoreResponse::from)
                        .toList()
        );
    }
}
