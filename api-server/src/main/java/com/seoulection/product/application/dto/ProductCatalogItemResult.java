package com.seoulection.product.application.dto;

import com.seoulection.product.domain.entity.ProductCatalogSummary;

import java.math.BigDecimal;

public record ProductCatalogItemResult(
        String productId,
        String productName,
        String brand,
        String category,
        String thumbnailUrl,
        Long mentionCount,
        BigDecimal adRatio,
        BigDecimal price
) {
    public static ProductCatalogItemResult from(ProductCatalogSummary product) {
        return new ProductCatalogItemResult(
                product.id(),
                product.name(),
                product.brand(),
                product.category(),
                product.thumbnailUrl(),
                product.mentionCount(),
                product.adRatio(),
                product.price()
        );
    }
}
