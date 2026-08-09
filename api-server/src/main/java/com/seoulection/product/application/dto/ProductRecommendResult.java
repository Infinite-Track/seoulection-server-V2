package com.seoulection.product.application.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.skin.domain.vo.CategoryScore;

import java.util.List;

public record ProductRecommendResult(
        @JsonProperty("user_id")
        Long userId,
        String algorithm,
        List<ProductRecommendationBatchResult> batches,
        @JsonProperty("survey_categories")
        List<CategoryScore> surveyCategories
) {
    public ProductRecommendResult {
        batches = batches == null ? List.of() : List.copyOf(batches);
        surveyCategories = surveyCategories == null ? List.of() : List.copyOf(surveyCategories);
    }

    public ProductRecommendResult(Long userId, String algorithm, List<ProductRecommendationBatchResult> batches) {
        this(userId, algorithm, batches, List.of());
    }
}
