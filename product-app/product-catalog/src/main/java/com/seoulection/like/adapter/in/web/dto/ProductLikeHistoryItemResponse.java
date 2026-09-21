package com.seoulection.like.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.like.application.dto.ProductLikeHistoryItemResult;

import java.math.BigDecimal;
import java.time.Instant;

public record ProductLikeHistoryItemResponse(
        @JsonProperty("product_id") String productId,
        @JsonProperty("product_name") String productName,
        String brand,
        String category,
        @JsonProperty("thumbnail_url") String thumbnailUrl,
        @JsonProperty("mention_count") Long mentionCount,
        @JsonProperty("ad_ratio") BigDecimal adRatio,
        @JsonProperty("liked_at") Instant likedAt
) {

    public static ProductLikeHistoryItemResponse from(ProductLikeHistoryItemResult result) {
        return new ProductLikeHistoryItemResponse(
                result.productId(),
                result.productName(),
                result.brand(),
                result.category(),
                result.thumbnailUrl(),
                result.mentionCount(),
                result.adRatio(),
                result.likedAt()
        );
    }
}
