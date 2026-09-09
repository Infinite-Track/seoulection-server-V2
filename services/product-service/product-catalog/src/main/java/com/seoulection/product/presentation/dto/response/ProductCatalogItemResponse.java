package com.seoulection.product.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.product.application.dto.ProductCatalogItemResult;

import java.math.BigDecimal;

public record ProductCatalogItemResponse(
        @JsonProperty("product_id") String productId,
        @JsonProperty("product_name") String productName,
        String brand,
        String category,
        @JsonProperty("thumbnail_url") String thumbnailUrl,
        @JsonProperty("mention_count") Long mentionCount,
        @JsonProperty("ad_ratio") BigDecimal adRatio,
        BigDecimal price
) {
    public static ProductCatalogItemResponse from(ProductCatalogItemResult result) {
        return new ProductCatalogItemResponse(
                result.productId(),
                result.productName(),
                result.brand(),
                result.category(),
                result.thumbnailUrl(),
                result.mentionCount(),
                result.adRatio(),
                result.price()
        );
    }
}
