package com.seoulection.product.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.product.application.dto.ProductScoreResult;
import com.seoulection.product.application.dto.FeatureContributionResult;

import java.util.List;

public record ProductScoreResponse(
        @JsonProperty("product_id")
        String productId,
        @JsonProperty("product_name")
        String productName,
        String brand,
        String category,
        @JsonProperty("recommendation_category")
        String recommendationCategory,
        @JsonProperty("thumbnail_url")
        String thumbnailUrl,
        @JsonProperty("final_score")
        double finalScore,
        @JsonProperty("match_score")
        double matchScore,
        @JsonProperty("dot_product")
        double dotProduct,
        @JsonProperty("cosine_similarity")
        double cosineSimilarity,
        @JsonProperty("need_weighted_product_strength")
        double needWeightedProductStrength,
        @JsonProperty("skin_type_score")
        double skinTypeScore,
        @JsonProperty("risk_penalty")
        double riskPenalty,
        boolean filtered,
        @JsonProperty("filter_reasons")
        List<String> filterReasons,
        @JsonProperty("matched_features")
        List<String> matchedFeatures,
        @JsonProperty("feature_contributions")
        List<FeatureContributionResult> featureContributions,
        @JsonProperty("recommendation_item_id")
        Long itemId
) {
    public static ProductScoreResponse from(ProductScoreResult result) {
        return new ProductScoreResponse(
                result.productId(),
                result.productName(),
                result.brand(),
                result.category(),
                result.recommendationCategory(),
                result.thumbnailUrl(),
                result.finalScore(),
                result.matchScore(),
                result.dotProduct(),
                result.cosineSimilarity(),
                result.needWeightedProductStrength(),
                result.skinTypeScore(),
                result.riskPenalty(),
                result.filtered(),
                result.filterReasons(),
                result.matchedFeatures(),
                result.featureContributions(),
                result.itemId()
        );
    }
}
