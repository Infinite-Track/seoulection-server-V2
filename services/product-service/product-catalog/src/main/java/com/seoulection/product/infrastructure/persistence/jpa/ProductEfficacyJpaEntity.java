package com.seoulection.product.infrastructure.persistence.jpa;

import com.seoulection.product.domain.entity.ProductEfficacyEffect;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "product_efficacies")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductEfficacyJpaEntity {
    @Id private Integer id;
    @Column(name = "product_catalog_id", nullable = false) private String productId;
    @Column(nullable = false) private String content;
    // 기여 성분은 jsonb 이름 목록이 아니라 product_ingredient 행과의 연결이다(V22). 한 성분이 여러 효능에 기여한다.
    @ManyToMany
    @JoinTable(name = "product_ingredient_efficacy",
            joinColumns = @JoinColumn(name = "product_efficacy_id"),
            inverseJoinColumns = @JoinColumn(name = "product_ingredient_id"))
    @OrderBy("inciOrder ASC, id ASC")
    private List<ProductIngredientJpaEntity> contributingIngredients = new ArrayList<>();
    @Column(name = "contributing_ingredient_count", nullable = false) private Integer count;
    @Column(name = "composite_strength") private String strength;
    @Column(name = "best_evidence_level") private String evidenceLevel;

    public ProductEfficacyEffect toEffect() {
        String target = content == null ? "" : content.replace('_', ' ');
        StringBuilder label = new StringBuilder();
        for (String part : target.split(" ")) {
            if (!part.isBlank()) {
                if (label.length() > 0) label.append(' ');
                label.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
            }
        }
        target = label.toString();
        List<String> ingredientNames = contributingIngredients.stream()
                .map(ProductIngredientJpaEntity::rawName)
                .toList();
        return new ProductEfficacyEffect(target, count, ingredientNames, strength, evidenceLevel);
    }
    public String productId() { return productId; }
}
