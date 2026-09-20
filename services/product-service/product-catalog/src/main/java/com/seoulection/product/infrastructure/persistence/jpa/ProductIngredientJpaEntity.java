package com.seoulection.product.infrastructure.persistence.jpa;

import com.seoulection.product.domain.entity.ProductIngredientAnalysis;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.List;

@Entity
@Table(name = "product_ingredient")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductIngredientJpaEntity {
    @Id private Long id;
    @Column(name = "product_id", nullable = false, length = 64) private String productId;
    @Column(name = "raw_name", nullable = false, length = 300) private String rawName;
    @Column(name = "inci_order") private Integer inciOrder;
    @Column(name = "inci_name") private String inciName;
    @Column(name = "safety_score") private Integer safetyScore;
    @Column(name = "safety_level") private String safetyLevel;
    @Column(name = "is_allergen") private Boolean allergen;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "allergen_types", columnDefinition = "jsonb") private List<String> allergenTypes;
    @Column(name = "comedogenicity_rating") private Integer comedogenicityRating;
    @Column(name = "irritancy_potential") private String irritancyPotential;
    @Column(name = "pregnancy_safe") private Boolean pregnancySafe;
    @Column(name = "inci_found") private Boolean found;

    public ProductIngredientAnalysis toDomain() {
        return new ProductIngredientAnalysis(
                inciName == null ? rawName : inciName,
                safetyScore, safetyLevel, Boolean.TRUE.equals(allergen),
                allergenTypes == null ? List.of() : allergenTypes,
                comedogenicityRating, irritancyPotential, pregnancySafe,
                Boolean.TRUE.equals(found)
        );
    }

    public String rawName() { return rawName; }
}
