package com.seoulection.recommendation.application.dto;

import java.util.List;

public record RecommendationHistoryPageResult(
        List<RecommendationHistoryBatchResult> batches,
        String nextCursor,
        boolean hasNext
) {
}
