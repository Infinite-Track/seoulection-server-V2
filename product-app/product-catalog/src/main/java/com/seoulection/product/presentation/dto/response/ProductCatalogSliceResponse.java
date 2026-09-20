package com.seoulection.product.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.product.application.dto.ProductCatalogSliceResult;

import java.util.List;

public record ProductCatalogSliceResponse(
        List<ProductCatalogItemResponse> items,
        @JsonProperty("next_cursor") String nextCursor,
        @JsonProperty("has_next") boolean hasNext
) {
    public static ProductCatalogSliceResponse from(ProductCatalogSliceResult result) {
        return new ProductCatalogSliceResponse(
                result.items().stream()
                        .map(ProductCatalogItemResponse::from)
                        .toList(),
                result.nextCursor(),
                result.hasNext()
        );
    }
}
