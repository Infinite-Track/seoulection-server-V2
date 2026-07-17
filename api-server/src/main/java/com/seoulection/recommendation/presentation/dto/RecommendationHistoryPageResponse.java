package com.seoulection.recommendation.presentation.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.recommendation.application.dto.RecommendationHistoryPageResult;

import java.util.List;

public record RecommendationHistoryPageResponse(
        List<RecommendationHistoryBatchResponse> batches,
        @JsonProperty("next_cursor") String nextCursor,
        @JsonProperty("has_next") boolean hasNext
) {
    public static RecommendationHistoryPageResponse from(RecommendationHistoryPageResult result) {
        return new RecommendationHistoryPageResponse(
                result.batches().stream()
                        .map(RecommendationHistoryBatchResponse::from)
                        .toList(),
                result.nextCursor(),
                result.hasNext()
        );
    }
}
