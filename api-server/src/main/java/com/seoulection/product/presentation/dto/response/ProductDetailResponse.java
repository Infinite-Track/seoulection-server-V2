package com.seoulection.product.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.product.application.dto.ProductDetailResult;

import java.math.BigDecimal;

public record ProductDetailResponse(
        @JsonProperty("product_id")
        String productId,
        @JsonProperty("product_name")
        String productName,
        String brand,
        String category,
        @JsonProperty("thumbnail_url")
        String thumbnailUrl,
        @JsonProperty("mention_count")
        Long mentionCount,
        @JsonProperty("ad_ratio")
        BigDecimal adRatio,
        String content,
        String url,
        String domain
) {
    public static ProductDetailResponse from(ProductDetailResult product) {
        return new ProductDetailResponse(
                product.productId(),
                product.productName(),
                product.brand(),
                product.category(),
                product.thumbnailUrl(),
                product.mentionCount(),
                product.adRatio(),
                product.content(),
                product.url(),
                product.domain()
        );
    }
}
