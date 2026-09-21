package com.seoulection.like.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.like.application.dto.ProductLikeStatusResult;

public record ProductLikeStatusResponse(
        @JsonProperty("product_id")
        String productId,
        boolean liked
) {

    public static ProductLikeStatusResponse from(ProductLikeStatusResult result) {
        return new ProductLikeStatusResponse(
                result.productId(),
                result.liked()
        );
    }
}
