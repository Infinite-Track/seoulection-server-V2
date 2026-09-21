package com.seoulection.product.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.product.application.dto.HomeProductItemResult;
import com.seoulection.product.application.dto.ProductCatalogItemResult;

import java.math.BigDecimal;

public record HomeProductItemResponse(
        @JsonProperty("product_id") String productId,
        @JsonProperty("product_name") String productName,
        String brand,
        String category,
        @JsonProperty("thumbnail_url") String thumbnailUrl,
        @JsonProperty("mention_count") Long mentionCount,
        @JsonProperty("ad_ratio") BigDecimal adRatio,
        BigDecimal price,
        /** 로그인한 유저가 최신 피부 리포트에서 처음 추천받은 상품이면 true. 비회원은 항상 false다. */
        boolean recommended
) {
    public static HomeProductItemResponse from(HomeProductItemResult result) {
        ProductCatalogItemResult product = result.product();
        return new HomeProductItemResponse(
                product.productId(),
                product.productName(),
                product.brand(),
                product.category(),
                product.thumbnailUrl(),
                product.mentionCount(),
                product.adRatio(),
                product.price(),
                result.recommended()
        );
    }
}
