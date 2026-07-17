package com.seoulection.product.application.dto;

import java.util.List;

public record ProductCatalogSliceResult(
        List<ProductCatalogItemResult> items,
        String nextCursor,
        boolean hasNext
) {
}
