package com.seoulection.product.application.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record ProductScoreResult(
        @JsonProperty("product_id")
        String productId,
        @JsonProperty("product_name")
        String productName,
        String brand,
        /** 카탈로그 원본 분류("Serum", "Ampoule"…). 화면 탭 키가 아니다. */
        String category,
        /** 화면 탭 키("treatments", "face masks"…). 추천 서버가 분류해 내려준다. */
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
        /** 회원 추천에서 저장 뒤 채워지는 이 추천의 고유 id — "왜 이 제품인지" 상세 조회 키. 비회원은 항상 null. */
        @JsonProperty("recommendation_item_id")
        Long itemId
) {
    public ProductScoreResult withItemId(Long itemId) {
        return new ProductScoreResult(
                productId, productName, brand, category, recommendationCategory, thumbnailUrl,
                finalScore, matchScore, dotProduct, cosineSimilarity,
                needWeightedProductStrength, skinTypeScore, riskPenalty,
                filtered, filterReasons, matchedFeatures, featureContributions,
                itemId
        );
    }
}
