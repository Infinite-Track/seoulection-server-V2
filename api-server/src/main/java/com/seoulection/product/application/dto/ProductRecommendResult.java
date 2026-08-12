package com.seoulection.product.application.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.skin.domain.vo.CategoryScore;

import java.util.List;

/**
 * @param results 점수 내림차순 평면 목록. 카테고리로 묶지 않는다 — 각 항목이 category를 갖고
 *                있으므로 화면이 필요하면 그걸로 나눈다.
 */
public record ProductRecommendResult(
        @JsonProperty("user_id")
        Long userId,
        String algorithm,
        List<ProductScoreResult> results,
        @JsonProperty("survey_categories")
        List<CategoryScore> surveyCategories
) {
    public ProductRecommendResult {
        results = results == null ? List.of() : List.copyOf(results);
        surveyCategories = surveyCategories == null ? List.of() : List.copyOf(surveyCategories);
    }

    public ProductRecommendResult(Long userId, String algorithm, List<ProductScoreResult> results) {
        this(userId, algorithm, results, List.of());
    }
}
