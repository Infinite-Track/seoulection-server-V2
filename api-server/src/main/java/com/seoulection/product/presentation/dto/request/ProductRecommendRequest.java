package com.seoulection.product.presentation.dto.request;

public record ProductRecommendRequest(
        Long skinReportId,
        Integer limit,
        String algorithm,
        String category
) {
}
