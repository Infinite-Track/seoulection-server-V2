package com.seoulection.product.infrastructure.persistence.jpa;

import com.seoulection.TestcontainersConfiguration;
import com.seoulection.product.domain.entity.ProductInciAnalysis;
import com.seoulection.product.domain.repository.ProductInciAnalysisRepository;
import com.seoulection.product.domain.vo.ProductId;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class JpaProductInciAnalysisRepositoryTest {

    @Autowired
    ProductInciAnalysisRepository repository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    EntityManager entityManager;

    @Test
    @DisplayName("CSV와 같은 JSONB 구조를 typed INCI 분석 도메인으로 읽는다")
    void findByProductId() {
        jdbcTemplate.update("insert into products_catalog (id, name) values (?, ?)", "product-1", "Test product");
        String ingredients = """
                {
                  "declared": ["Water", "Glycerin"],
                  "parsed": [{
                    "inciName": "GLYCERIN",
                    "safetyScore": 9,
                    "safetyLevel": "safe",
                    "isAllergen": false,
                    "allergenTypes": [],
                    "comedogenicityRating": 0,
                    "irritancyPotential": "none",
                    "pregnancySafe": true,
                    "found": true
                  }]
                }
                """;
        String effects = """
                [{
                  "target": "hydration",
                  "contributingIngredientCount": 1,
                  "contributingIngredients": ["GLYCERIN"],
                  "compositeStrength": "strong",
                  "bestEvidenceLevel": "rct"
                }]
                """;
        jdbcTemplate.update("""
                        insert into product_inci_analysis (
                            product_id,
                            ingredients,
                            effects,
                            overall_safety_score,
                            inci_coverage,
                            ingredient_source,
                            schema_version,
                            analyzed_at
                        ) values (?, cast(? as jsonb), cast(? as jsonb), ?, ?, ?, ?, now())
                        """,
                "product-1",
                ingredients,
                effects,
                8.0,
                0.95,
                "official_site",
                1
        );
        entityManager.clear();

        ProductInciAnalysis analysis = repository
                .findByProductId(new ProductId("product-1"))
                .orElseThrow();

        assertThat(analysis.ingredients().declared())
                .containsExactly("Water", "Glycerin");
        assertThat(analysis.ingredients().parsed().get(0).inciName())
                .isEqualTo("GLYCERIN");
        assertThat(analysis.effects().get(0).target()).isEqualTo("hydration");
        assertThat(analysis.effects().get(0).contributingIngredients())
                .containsExactly("GLYCERIN");
    }
}
