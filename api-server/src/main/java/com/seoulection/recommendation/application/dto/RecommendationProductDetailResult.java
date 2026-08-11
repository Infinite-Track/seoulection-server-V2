package com.seoulection.recommendation.application.dto;

import com.seoulection.product.application.dto.ProductReviewResult;
import com.seoulection.product.application.dto.ProductReviewSummaryResult;
import com.seoulection.product.application.dto.YoutuberReviewResult;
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
        BigDecimal price,
        String content,
        String url,
        String domain,
        BigDecimal finalScore,
        BigDecimal riskScore,
        BigDecimal overallSafetyScore,
        BigDecimal inciCoverage,
        List<FeatureReason> topFeatures,
        Ingredients ingredients,
        List<ProductReviewResult> productReviews,
        List<YoutuberReviewResult> youtuberReviews,
        ProductReviewSummaryResult reviewSummary
) {
    public RecommendationProductDetailResult {
        topFeatures = topFeatures == null ? List.of() : List.copyOf(topFeatures);
        productReviews = productReviews == null ? List.of() : List.copyOf(productReviews);
        youtuberReviews = youtuberReviews == null ? List.of() : List.copyOf(youtuberReviews);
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
            String description,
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
