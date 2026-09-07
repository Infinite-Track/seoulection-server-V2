package com.seoulection.product.application.dto;

import java.util.List;

public record HomeSectionResult(
        String sectionId,
        String title,
        List<ProductCatalogItemResult> items
) {
}
