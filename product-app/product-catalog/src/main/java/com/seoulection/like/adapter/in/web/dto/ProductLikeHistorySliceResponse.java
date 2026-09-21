package com.seoulection.like.adapter.in.web.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.like.application.dto.ProductLikeHistorySliceResult;

import java.util.List;

public record ProductLikeHistorySliceResponse(
        List<ProductLikeHistoryItemResponse> items,
        @JsonProperty("next_cursor") String nextCursor,
        @JsonProperty("has_next") boolean hasNext
) {

    public static ProductLikeHistorySliceResponse from(ProductLikeHistorySliceResult result) {
        return new ProductLikeHistorySliceResponse(
                result.items().stream()
                        .map(ProductLikeHistoryItemResponse::from)
                        .toList(),
                result.nextCursor(),
                result.hasNext()
        );
    }
}
