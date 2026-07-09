package com.seoulection.product.domain.entity;

public record Product(
        String id,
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
}
