package com.seoulection.recommendation.application.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record RecommendationProductDetailResult(
        UUID batchId,
        String productId,
        String productName,
        String brand,
        String category,
        String thumbnailUrl,
        String url,
        String domain,
        BigDecimal finalScore,
        BigDecimal riskScore,
        BigDecimal overallSafetyScore,
        BigDecimal inciCoverage,
        List<FeatureReason> topFeatures,
        Ingredients ingredients
) {
    public RecommendationProductDetailResult {
        topFeatures = topFeatures == null ? List.of() : List.copyOf(topFeatures);
    }

    public record FeatureReason(
            String feature,
            double skinScore,
            double contribution,
            List<Effect> effects
    ) {
        public FeatureReason {
            effects = effects == null ? List.of() : List.copyOf(effects);
        }
    }

    public record Effect(
            String target,
            String strength,
            String evidenceLevel,
            List<String> contributingIngredients
    ) {
        public Effect {
            contributingIngredients = contributingIngredients == null
                    ? List.of()
                    : List.copyOf(contributingIngredients);
        }
    }

    public record Ingredients(
            List<String> declared,
            List<AnalyzedIngredient> analyzed
    ) {
        public Ingredients {
            declared = declared == null ? List.of() : List.copyOf(declared);
            analyzed = analyzed == null ? List.of() : List.copyOf(analyzed);
        }
    }

    public record AnalyzedIngredient(
            String inciName,
            Integer safetyScore,
            String safetyLevel,
            boolean allergen,
            List<String> allergenTypes,
            Integer comedogenicityRating,
            String irritancyPotential,
            Boolean pregnancySafe,
            boolean found
    ) {
        public AnalyzedIngredient {
            allergenTypes = allergenTypes == null
                    ? List.of()
                    : List.copyOf(allergenTypes);
        }
    }
}
