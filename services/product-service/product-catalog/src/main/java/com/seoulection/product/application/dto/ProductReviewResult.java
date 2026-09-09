package com.seoulection.product.application.dto;

public record ProductReviewResult(
        String category,
        String positiveRaw,
        String negativeRaw,
        String functionalCosmeticStatus,
        String positiveTag,
        Integer positiveTagCount,
        String negativeTag,
        Integer negativeTagCount
) {}
