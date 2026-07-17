package com.seoulection.product.application.dto;

import com.seoulection.product.domain.entity.ProductCatalog;
import com.seoulection.product.domain.vo.ProductUrl;

import java.math.BigDecimal;

public record ProductDetailResult(
        String productId,
        String productName,
        String brand,
        String category,
        String thumbnailUrl,
        Long mentionCount,
        BigDecimal adRatio,
        String content,
        String url,
        String domain
) {
    public static ProductDetailResult from(ProductCatalog product) {
        ProductUrl productUrl = product.productUrl();
        return new ProductDetailResult(
                product.id(),
                product.name(),
                product.brand(),
                product.category(),
                product.thumbnailUrl(),
                product.mentionCount(),
                product.adRatio(),
                product.content(),
                productUrl == null ? null : productUrl.url(),
                productUrl == null ? null : productUrl.domain()
        );
    }
}
