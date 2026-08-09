package com.seoulection.product.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.product.application.dto.ProductRecommendResult;
import com.seoulection.skin.domain.vo.CategoryScore;

import java.util.List;

public record ProductRecommendResponse(
        @JsonProperty("user_id")
        Long userId,
        String algorithm,
        List<ProductRecommendationBatchResponse> batches,
        @JsonProperty("survey_categories")
        List<CategoryScore> surveyCategories
) {
    public static ProductRecommendResponse from(ProductRecommendResult result) {
        return new ProductRecommendResponse(
                result.userId(),
                result.algorithm(),
                result.batches().stream()
                        .map(ProductRecommendationBatchResponse::from)
                        .toList(),
                result.surveyCategories()
        );
    }
}
