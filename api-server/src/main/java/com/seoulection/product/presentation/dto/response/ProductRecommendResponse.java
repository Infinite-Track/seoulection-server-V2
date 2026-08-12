package com.seoulection.product.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.product.application.dto.ProductRecommendResult;
import com.seoulection.skin.domain.vo.CategoryScore;

import java.util.List;

public record ProductRecommendResponse(
        @JsonProperty("user_id")
        Long userId,
        String algorithm,
        List<ProductScoreResponse> results,
        @JsonProperty("survey_categories")
        List<CategoryScore> surveyCategories
) {
    public static ProductRecommendResponse from(ProductRecommendResult result) {
        return new ProductRecommendResponse(
                result.userId(),
                result.algorithm(),
                result.results().stream()
                        .map(ProductScoreResponse::from)
                        .toList(),
                result.surveyCategories()
        );
    }
}
