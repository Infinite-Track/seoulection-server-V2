package com.seoulection.product.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.product.application.dto.HomeSectionResult;

import java.util.List;

public record HomeSectionResponse(
        @JsonProperty("section_id") String sectionId,
        String title,
        List<ProductCatalogItemResponse> items
) {
    public static HomeSectionResponse from(HomeSectionResult result) {
        return new HomeSectionResponse(
                result.sectionId(),
                result.title(),
                result.items().stream()
                        .map(ProductCatalogItemResponse::from)
                        .toList()
        );
    }
}
