package com.seoulection.product.domain.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ProductInciAnalysis(
        String productId,
        ProductInciIngredients ingredients,
        List<ProductEfficacyEffect> effects,
        BigDecimal overallSafetyScore,
        BigDecimal inciCoverage,
        String ingredientSource,
        int schemaVersion,
        Instant analyzedAt
) {
    public ProductInciAnalysis {
        ingredients = ingredients == null
                ? new ProductInciIngredients(List.of(), List.of())
                : ingredients;
        effects = effects == null ? List.of() : List.copyOf(effects);
    }
}
