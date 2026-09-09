package com.seoulection.product.domain.entity;

import java.util.List;

public record ProductEfficacyEffect(
        String target,
        Integer contributingIngredientCount,
        List<String> contributingIngredients,
        String compositeStrength,
        String bestEvidenceLevel
) {
    public ProductEfficacyEffect {
        contributingIngredients = contributingIngredients == null
                ? List.of()
                : List.copyOf(contributingIngredients);
    }
}
