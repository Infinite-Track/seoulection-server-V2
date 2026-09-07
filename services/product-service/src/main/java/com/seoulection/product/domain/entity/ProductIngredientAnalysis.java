package com.seoulection.product.domain.entity;

import java.util.List;

public record ProductIngredientAnalysis(
        String inciName,
        Integer safetyScore,
        String safetyLevel,
        boolean isAllergen,
        List<String> allergenTypes,
        Integer comedogenicityRating,
        String irritancyPotential,
        Boolean pregnancySafe,
        boolean found
) {
    public ProductIngredientAnalysis {
        allergenTypes = allergenTypes == null ? List.of() : List.copyOf(allergenTypes);
    }
}
