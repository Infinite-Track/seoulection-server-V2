package com.seoulection.product.application.dto;

import java.util.List;

/** 공개 상품 상세에서 보여줄 성분 분석 요약. 추천/피부 점수는 포함하지 않는다. */
public record ProductDetailAnalysisResult(
        List<String> declaredIngredients,
        List<Ingredient> analyzedIngredients,
        List<Effect> effects
) {
    public record Ingredient(
            String inciName,
            Integer safetyScore,
            String safetyLevel,
            boolean isAllergen,
            List<String> allergenTypes,
            Integer comedogenicityRating,
            String irritancyPotential,
            Boolean pregnancySafe,
            boolean found
    ) {}

    public record Effect(
            String target,
            String description,
            Integer contributingIngredientCount,
            List<String> contributingIngredients,
            String compositeStrength,
            String bestEvidenceLevel
    ) {}
}
