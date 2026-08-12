package com.seoulection.recommendation.application.dto;

import com.seoulection.product.domain.entity.ProductCatalogSummary;
import com.seoulection.recommendation.domain.entity.RecommendationItem;
import com.seoulection.recommendation.domain.entity.RecommendationItemEntry;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public record RecommendationHistoryItemResult(
        Long recommendationItemId,
        Long skinReportId,
        String algorithmVersion,
        Instant recommendedAt,
        String productId,
        int rank,
        String productName,
        String brand,
        String category,
        String thumbnailUrl,
        Long mentionCount,
        BigDecimal adRatio,
        BigDecimal finalScore,
        BigDecimal riskScore,
        List<String> matchedFeatures,
        Map<String, Object> scoreDetail
) {
    public static RecommendationHistoryItemResult from(RecommendationItemEntry entry) {
        RecommendationItem item = entry.item();
        ProductCatalogSummary product = entry.product();

        return new RecommendationHistoryItemResult(
                item.id(),
                item.skinReportId(),
                item.algorithmVersion(),
                item.recommendedAt(),
                item.productId(),
                item.rank(),
                product == null ? null : product.name(),
                item.brandName(),
                item.categoryName(),
                product == null ? null : product.thumbnailUrl(),
                product == null ? null : product.mentionCount(),
                product == null ? null : product.adRatio(),
                item.finalScore(),
                item.riskScore(),
                item.matchedFeatures(),
                item.scoreDetail()
        );
    }
}
