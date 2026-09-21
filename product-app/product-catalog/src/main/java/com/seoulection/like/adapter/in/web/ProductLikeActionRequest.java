package com.seoulection.like.adapter.in.web;

import com.seoulection.like.application.dto.ProductLikeAction;
import com.seoulection.productevent.domain.ProductEventSource;

public record ProductLikeActionRequest(
        Long recommendationItemId,
        ProductEventSource source
) {
    public ProductLikeAction toAction() {
        return new ProductLikeAction(recommendationItemId, source);
    }
}
