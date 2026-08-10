package com.seoulection.product.application.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record ProductScoreResult(
        @JsonProperty("product_id")
        String productId,
        @JsonProperty("product_name")
        String productName,
        String brand,
        String category,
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
        List<FeatureContributionResult> featureContributions
) {
}
