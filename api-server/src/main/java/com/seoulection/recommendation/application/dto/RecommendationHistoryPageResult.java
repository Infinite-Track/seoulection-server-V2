package com.seoulection.recommendation.application.dto;

import java.util.List;

public record RecommendationHistoryPageResult(
        List<RecommendationHistoryItemResult> items,
        String nextCursor,
        boolean hasNext
) {
}
