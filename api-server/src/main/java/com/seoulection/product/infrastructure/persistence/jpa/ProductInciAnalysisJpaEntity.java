package com.seoulection.product.infrastructure.persistence.jpa;

import com.seoulection.product.domain.entity.ProductEfficacyEffect;
import com.seoulection.product.domain.entity.ProductInciAnalysis;
import com.seoulection.product.domain.entity.ProductInciIngredients;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Entity
@Table(name = "product_inci_analysis")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductInciAnalysisJpaEntity {

    @Id
    @Column(name = "product_id", length = 64)
    private String productId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false)
    private ProductInciIngredients ingredients;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false)
    private List<ProductEfficacyEffect> effects;

    @Column(name = "overall_safety_score", precision = 5, scale = 2)
    private BigDecimal overallSafetyScore;

    @Column(name = "inci_coverage", precision = 5, scale = 4)
    private BigDecimal inciCoverage;

    @Column(name = "ingredient_source", length = 50)
    private String ingredientSource;

    @Column(name = "schema_version", nullable = false)
    private int schemaVersion;

    @Column(name = "analyzed_at", nullable = false)
    private Instant analyzedAt;

    ProductInciAnalysis toDomain() {
        return new ProductInciAnalysis(
                productId,
                ingredients,
                effects,
                overallSafetyScore,
                inciCoverage,
                ingredientSource,
                schemaVersion,
                analyzedAt
        );
    }
}
