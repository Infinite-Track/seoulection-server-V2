package com.seoulection.product.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.product.application.dto.ProductRecommendResult;

import java.util.List;

public record ProductRecommendResponse(
        @JsonProperty("user_id")
        Long userId,
        String algorithm,
        List<ProductRecommendationBatchResponse> batches
) {
    public static ProductRecommendResponse from(ProductRecommendResult result) {
        return new ProductRecommendResponse(
                result.userId(),
                result.algorithm(),
                result.batches().stream()
                        .map(ProductRecommendationBatchResponse::from)
                        .toList()
        );
    }
}
