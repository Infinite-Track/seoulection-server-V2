package com.seoulection.recommendation.infrastructure.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "products_normalized")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductNormalizedJpaEntity {

    @Id
    @Column(name = "product_id", length = 64)
    private String productId;

    @Column(precision = 8, scale = 3, nullable = false)
    private BigDecimal darkCircle;
    @Column(precision = 8, scale = 3, nullable = false)
    private BigDecimal wrinkle;
    @Column(precision = 8, scale = 3, nullable = false)
    private BigDecimal oilyIntensity;
    @Column(precision = 8, scale = 3, nullable = false)
    private BigDecimal pores;
    @Column(precision = 8, scale = 3, nullable = false)
    private BigDecimal blackhead;
    @Column(precision = 8, scale = 3, nullable = false)
    private BigDecimal acne;
    @Column(precision = 8, scale = 3, nullable = false)
    private BigDecimal sensitivity;
    @Column(precision = 8, scale = 3, nullable = false)
    private BigDecimal melanin;
    @Column(precision = 8, scale = 3, nullable = false)
    private BigDecimal water;
    @Column(precision = 8, scale = 3, nullable = false)
    private BigDecimal rough;
    @Column(precision = 8, scale = 3, nullable = false)
    private BigDecimal redSpot;
    @Column(precision = 8, scale = 3, nullable = false)
    private BigDecimal skinTypeDry;
    @Column(precision = 8, scale = 3, nullable = false)
    private BigDecimal skinTypeCombination;
    @Column(precision = 8, scale = 3, nullable = false)
    private BigDecimal skinTypeNormal;
    @Column(precision = 8, scale = 3, nullable = false)
    private BigDecimal skinTypeOily;
    @Column(precision = 8, scale = 3, nullable = false)
    private BigDecimal allergenRisk;
    @Column(precision = 8, scale = 3, nullable = false)
    private BigDecimal pregnancyRisk;
    @Column(precision = 8, scale = 3, nullable = false)
    private BigDecimal comedogenicityRisk;
    @Column(precision = 8, scale = 3, nullable = false)
    private BigDecimal fragranceRisk;
    @Column(precision = 8, scale = 3, nullable = false)
    private BigDecimal irritancyRisk;

    @Column(nullable = false)
    private Instant summarizedAt;
}
