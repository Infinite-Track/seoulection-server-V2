package com.seoulection.recommendation.domain.entity;

import java.time.Instant;
import java.util.UUID;

/** 한 번의 추천 요청으로 생성된 추천 묶음. */
public record RecommendationBatch(
        UUID batchId,
        Long userId,
        Long skinReportId,
        String algorithmVersion,
        Instant recommendedAt
) {
}
