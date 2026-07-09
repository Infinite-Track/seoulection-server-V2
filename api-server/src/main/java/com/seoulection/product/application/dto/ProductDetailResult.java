package com.seoulection.product.application.dto;

import com.seoulection.product.domain.entity.Product;

public record ProductDetailResult(
        String productId,
        String productName,
        String brand,
        String category,
        double water,
        double oilyIntensity,
        double pores,
        double blackhead,
        double acne,
        double wrinkle,
        double darkCircle,
        double sensitivity,
        double melanin,
        double rough,
        double redSpot,
        double allergenRisk,
        double comedogenicityRisk,
        double fragranceRisk,
        double irritancyRisk,
        double pregnancyRisk,
        double skinTypeDry,
        double skinTypeOily,
        double skinTypeCombination,
        double skinTypeNormal,
        String summarizedAt
) {
    public static ProductDetailResult from(Product product) {
        return new ProductDetailResult(
                product.id(),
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
