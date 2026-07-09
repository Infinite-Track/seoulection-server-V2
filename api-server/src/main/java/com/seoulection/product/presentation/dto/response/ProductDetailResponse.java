package com.seoulection.product.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.product.application.dto.ProductDetailResult;

public record ProductDetailResponse(
        @JsonProperty("product_id")
        String productId,
        @JsonProperty("product_name")
        String productName,
        String brand,
        String category,
        double water,
        @JsonProperty("oily_intensity")
        double oilyIntensity,
        double pores,
        double blackhead,
        double acne,
        double wrinkle,
        @JsonProperty("dark_circle")
        double darkCircle,
        double sensitivity,
        double melanin,
        double rough,
        @JsonProperty("red_spot")
        double redSpot,
        @JsonProperty("allergen_risk")
        double allergenRisk,
        @JsonProperty("comedogenicity_risk")
        double comedogenicityRisk,
        @JsonProperty("fragrance_risk")
        double fragranceRisk,
        @JsonProperty("irritancy_risk")
        double irritancyRisk,
        @JsonProperty("pregnancy_risk")
        double pregnancyRisk,
        @JsonProperty("skin_type_dry")
        double skinTypeDry,
        @JsonProperty("skin_type_oily")
        double skinTypeOily,
        @JsonProperty("skin_type_combination")
        double skinTypeCombination,
        @JsonProperty("skin_type_normal")
        double skinTypeNormal,
        @JsonProperty("summarized_at")
        String summarizedAt
) {
    public static ProductDetailResponse from(ProductDetailResult product) {
        return new ProductDetailResponse(
                product.productId(),
                product.productName(),
                product.brand(),
                product.category(),
                product.water(),
                product.oilyIntensity(),
                product.pores(),
                product.blackhead(),
                product.acne(),
                product.wrinkle(),
                product.darkCircle(),
                product.sensitivity(),
                product.melanin(),
                product.rough(),
                product.redSpot(),
                product.allergenRisk(),
                product.comedogenicityRisk(),
                product.fragranceRisk(),
                product.irritancyRisk(),
                product.pregnancyRisk(),
                product.skinTypeDry(),
                product.skinTypeOily(),
                product.skinTypeCombination(),
                product.skinTypeNormal(),
                product.summarizedAt()
        );
    }
}
