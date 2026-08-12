package com.seoulection.recommendation.domain.vo;

import java.time.Instant;

/** 최신순 정렬의 경계를 정확히 지시하는 복합 커서. */
public record RecommendationHistoryCursor(
        Instant recommendedAt,
        Long itemId
) {
}
