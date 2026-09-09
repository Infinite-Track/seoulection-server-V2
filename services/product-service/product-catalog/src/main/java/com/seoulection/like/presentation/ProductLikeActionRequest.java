package com.seoulection.like.presentation;

import com.seoulection.productevent.domain.ProductEventSource;

public record ProductLikeActionRequest(
        Long recommendationItemId,
        ProductEventSource source
) {
    public ProductEventSource sourceOrDefault() {
        return source == null ? ProductEventSource.PRODUCT_DETAIL : source;
    }
}
