package com.seoulection.like.application.dto;

import com.seoulection.product.domain.entity.ProductCatalogSummary;

import java.math.BigDecimal;
import java.time.Instant;

public record ProductLikeHistoryItemResult(
        String productId,
        String productName,
        String brand,
        String category,
        String thumbnailUrl,
        Long mentionCount,
        BigDecimal adRatio,
        Instant likedAt
) {

    public static ProductLikeHistoryItemResult from(
            ProductCatalogSummary product,
            Instant likedAt
    ) {
        return new ProductLikeHistoryItemResult(
                product.id(),
                product.name(),
                product.brand(),
                product.category(),
                product.thumbnailUrl(),
                product.mentionCount(),
                product.adRatio(),
                likedAt
        );
    }
}
