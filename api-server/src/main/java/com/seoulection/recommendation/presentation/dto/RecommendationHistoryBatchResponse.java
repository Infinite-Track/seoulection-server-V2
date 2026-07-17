package com.seoulection.recommendation.presentation.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.recommendation.application.dto.RecommendationHistoryBatchResult;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record RecommendationHistoryBatchResponse(
        @JsonProperty("batch_id") UUID batchId,
        @JsonProperty("skin_report_id") Long skinReportId,
        @JsonProperty("algorithm_version") String algorithmVersion,
        @JsonProperty("recommended_at") Instant recommendedAt,
        List<RecommendationHistoryItemResponse> items
) {
    public static RecommendationHistoryBatchResponse from(RecommendationHistoryBatchResult result) {
        return new RecommendationHistoryBatchResponse(
                result.batchId(),
                result.skinReportId(),
                result.algorithmVersion(),
                result.recommendedAt(),
                result.items().stream()
                        .map(RecommendationHistoryItemResponse::from)
                        .toList()
        );
    }
}
