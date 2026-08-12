package com.seoulection.recommendation.domain.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** 한 유저에게 한 시점에 추천된 제품 하나와 그때의 점수 스냅샷. */
public record RecommendationItem(
        Long id,
        Long userId,
        Long skinReportId,
        String algorithmVersion,
        Instant recommendedAt,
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
