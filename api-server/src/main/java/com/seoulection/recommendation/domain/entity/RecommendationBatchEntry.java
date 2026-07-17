package com.seoulection.recommendation.domain.entity;

import java.util.List;

/** 추천 배치와 그때 함께 추천된 제품 목록. */
public record RecommendationBatchEntry(
        RecommendationBatch batch,
        List<RecommendationItemEntry> items
) {
    public RecommendationBatchEntry {
        items = List.copyOf(items);
    }
}
