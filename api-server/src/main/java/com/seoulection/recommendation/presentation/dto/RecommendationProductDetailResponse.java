package com.seoulection.recommendation.presentation.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.product.application.dto.ProductReviewResult;
import com.seoulection.product.application.dto.ProductReviewSummaryResult;
import com.seoulection.product.application.dto.YoutuberReviewResult;
import com.seoulection.recommendation.application.dto.RecommendationProductDetailResult;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record RecommendationProductDetailResponse(
        @JsonProperty("batch_id")
        UUID batchId,
        @JsonProperty("product_id")
        String productId,
        @JsonProperty("product_name")
        String productName,
        String brand,
        String category,
        @JsonProperty("thumbnail_url")
        String thumbnailUrl,
        BigDecimal price,
        String content,
        String url,
        String domain,
        @JsonProperty("final_score")
        BigDecimal finalScore,
        @JsonProperty("risk_score")
        BigDecimal riskScore,
        @JsonProperty("overall_safety_score")
        BigDecimal overallSafetyScore,
        @JsonProperty("inci_coverage")
        BigDecimal inciCoverage,
        @JsonProperty("top_features")
        List<FeatureReasonResponse> topFeatures,
        IngredientsResponse ingredients,
        @JsonProperty("product_reviews")
        List<ProductReviewResult> productReviews,
        @JsonProperty("youtuber_reviews")
        List<YoutuberReviewResult> youtuberReviews,
        @JsonProperty("review_summary")
        ProductReviewSummaryResult reviewSummary
) {
    public static RecommendationProductDetailResponse from(
            RecommendationProductDetailResult result
    ) {
        return new RecommendationProductDetailResponse(
                result.batchId(),
                result.productId(),
                result.productName(),
                result.brand(),
                result.category(),
                result.thumbnailUrl(),
                result.price(),
                result.content(),
                result.url(),
                result.domain(),
                result.finalScore(),
                result.riskScore(),
                result.overallSafetyScore(),
                result.inciCoverage(),
                result.topFeatures().stream()
                        .map(FeatureReasonResponse::from)
                        .toList(),
                IngredientsResponse.from(result.ingredients()),
                result.productReviews(),
                result.youtuberReviews(),
                result.reviewSummary()
        );
    }

    public record FeatureReasonResponse(
            String feature,
            @JsonProperty("skin_score")
            double skinScore,
            double contribution,
            List<EffectResponse> effects
    ) {
        private static FeatureReasonResponse from(
                RecommendationProductDetailResult.FeatureReason reason
        ) {
            return new FeatureReasonResponse(
                    reason.feature(),
                    reason.skinScore(),
                    reason.contribution(),
                    reason.effects().stream()
                            .map(EffectResponse::from)
                            .toList()
            );
        }
    }

    public record EffectResponse(
            String target,
            String description,
            String strength,
            @JsonProperty("evidence_level")
            String evidenceLevel,
            @JsonProperty("contributing_ingredients")
            List<String> contributingIngredients
    ) {
        private static EffectResponse from(
                RecommendationProductDetailResult.Effect effect
        ) {
            return new EffectResponse(
                    effect.target(),
                    effect.description(),
                    effect.strength(),
                    effect.evidenceLevel(),
                    effect.contributingIngredients()
            );
        }
    }

    public record IngredientsResponse(
            List<String> declared,
            List<AnalyzedIngredientResponse> analyzed
    ) {
        private static IngredientsResponse from(
                RecommendationProductDetailResult.Ingredients ingredients
        ) {
            return new IngredientsResponse(
                    ingredients.declared(),
                    ingredients.analyzed().stream()
                            .map(AnalyzedIngredientResponse::from)
                            .toList()
            );
        }
    }

    public record AnalyzedIngredientResponse(
            @JsonProperty("inci_name")
            String inciName,
            @JsonProperty("safety_score")
            Integer safetyScore,
            @JsonProperty("safety_level")
            String safetyLevel,
            @JsonProperty("is_allergen")
            boolean allergen,
            @JsonProperty("allergen_types")
            List<String> allergenTypes,
            @JsonProperty("comedogenicity_rating")
            Integer comedogenicityRating,
            @JsonProperty("irritancy_potential")
            String irritancyPotential,
            @JsonProperty("pregnancy_safe")
            Boolean pregnancySafe,
            boolean found
    ) {
        private static AnalyzedIngredientResponse from(
                RecommendationProductDetailResult.AnalyzedIngredient ingredient
        ) {
            return new AnalyzedIngredientResponse(
                    ingredient.inciName(),
                    ingredient.safetyScore(),
                    ingredient.safetyLevel(),
                    ingredient.allergen(),
                    ingredient.allergenTypes(),
                    ingredient.comedogenicityRating(),
                    ingredient.irritancyPotential(),
                    ingredient.pregnancySafe(),
                    ingredient.found()
            );
        }
    }
}
