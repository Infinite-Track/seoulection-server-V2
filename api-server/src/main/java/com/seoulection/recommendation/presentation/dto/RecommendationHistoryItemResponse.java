package com.seoulection.recommendation.presentation.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.recommendation.application.dto.RecommendationHistoryItemResult;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public record RecommendationHistoryItemResponse(
        @JsonProperty("recommendation_item_id") Long recommendationItemId,
        @JsonProperty("skin_report_id") Long skinReportId,
        @JsonProperty("algorithm_version") String algorithmVersion,
        @JsonProperty("recommended_at") Instant recommendedAt,
        @JsonProperty("product_id") String productId,
        int rank,
        @JsonProperty("product_name") String productName,
        String brand,
        String category,
        @JsonProperty("thumbnail_url") String thumbnailUrl,
        @JsonProperty("mention_count") Long mentionCount,
        @JsonProperty("ad_ratio") BigDecimal adRatio,
        @JsonProperty("final_score") BigDecimal finalScore,
        @JsonProperty("risk_score") BigDecimal riskScore,
        @JsonProperty("matched_features") List<String> matchedFeatures,
        @JsonProperty("score_detail") Map<String, Object> scoreDetail
) {
    public static RecommendationHistoryItemResponse from(RecommendationHistoryItemResult result) {
        return new RecommendationHistoryItemResponse(
                result.recommendationItemId(),
                result.skinReportId(),
                result.algorithmVersion(),
                result.recommendedAt(),
                result.productId(),
                result.rank(),
                result.productName(),
                result.brand(),
                result.category(),
                result.thumbnailUrl(),
                result.mentionCount(),
                result.adRatio(),
                result.finalScore(),
                result.riskScore(),
                result.matchedFeatures(),
                result.scoreDetail()
        );
    }
}
