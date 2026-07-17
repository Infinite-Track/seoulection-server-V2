package com.seoulection.recommendation.domain.entity;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 추천 배치 안의 개별 제품과 추천 당시 점수 스냅샷. */
public record RecommendationItem(
        Long id,
        UUID batchId,
        String productId,
        int rank,
        String brandName,
        String categoryName,
        BigDecimal finalScore,
        BigDecimal riskScore,
        List<String> matchedFeatures,
        Map<String, Object> scoreDetail
) {
    public RecommendationItem {
        matchedFeatures = matchedFeatures == null ? List.of() : List.copyOf(matchedFeatures);
        scoreDetail = scoreDetail == null ? Map.of() : Map.copyOf(scoreDetail);
    }
}
