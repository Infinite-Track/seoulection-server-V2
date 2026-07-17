package com.seoulection.recommendation.application.dto;

import com.seoulection.recommendation.domain.entity.RecommendationBatch;
import com.seoulection.recommendation.domain.entity.RecommendationBatchEntry;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record RecommendationHistoryBatchResult(
        UUID batchId,
        Long skinReportId,
        String algorithmVersion,
        Instant recommendedAt,
        List<RecommendationHistoryItemResult> items
) {
    public static RecommendationHistoryBatchResult from(RecommendationBatchEntry entry) {
        RecommendationBatch batch = entry.batch();
        return new RecommendationHistoryBatchResult(
                batch.batchId(),
                batch.skinReportId(),
                batch.algorithmVersion(),
                batch.recommendedAt(),
                entry.items().stream()
                        .map(RecommendationHistoryItemResult::from)
                        .toList()
        );
    }
}
