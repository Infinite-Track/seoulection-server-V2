package com.seoulection.product.presentation;

import com.seoulection.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 상세 응답의 성분 분석·리뷰 키워드 계약(V1 #58~#62) — 정규화 테이블에서 읽는다.
 *
 * <p>{@code @SpringBootTest} 인 이유: 엔티티 매핑이 실제 마이그레이션(V16 의 INCI 컬럼, V17 의 효능·연결 테이블,
 * V15 의 reviews_keyword, V21 의 product_inci_analysis 제거) 위에서 맞는지 봐야 한다(#26).
 * 이 응답은 recommendation-service 의 {@code detail.py} 가 그대로 받아 추천 상세를 만든다 — 필드 이름이 곧 계약이다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ProductDetailAnalysisIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    private final String productId = "A" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    /** product_efficacies.id 는 자동 생성이 아니다(파이프라인이 준다) — 다른 테스트와 겹치지 않게 큰 값을 쓴다. */
    private final int efficacyId = 800_000 + (int) (Math.random() * 100_000);

    @BeforeEach
    void insertProduct() {
        jdbc.update("insert into products_catalog (id, name, brand, category) values (?, ?, ?, ?)",
                productId, "analysis test", "Brand", "Serum");
    }

    @AfterEach
    void cleanUp() {
        // product_ingredient 는 카탈로그 FK 가 없다(V5 에서 제거) — 직접 지운다. 연결 행은 cascade 로 같이 지워진다.
        jdbc.update("delete from product_ingredient where product_id = ?", productId);
        jdbc.update("delete from products_catalog where id = ?", productId);
    }

    @Test
    @DisplayName("★ 성분 분석과 효능을 정규화 테이블에서 읽는다 — 효능의 기여 성분은 연결 테이블의 성분 원문이다")
    void detail_readsNormalizedAnalysis() throws Exception {
        insertIngredient(1, "Water", null, null);
        long niacinamide = insertIngredient(2, "NIACINAMIDE", "Niacinamide", 1);
        jdbc.update("""
                insert into product_efficacies
                    (id, product_catalog_id, content, contributing_ingredient_count, composite_strength, best_evidence_level)
                values (?, ?, 'barrier_repair', 1, 'moderate', 'clinical')
                """, efficacyId, productId);
        jdbc.update("insert into product_ingredient_efficacy (product_ingredient_id, product_efficacy_id) values (?, ?)",
                niacinamide, efficacyId);

        mockMvc.perform(get("/api/v1/products/{id}", productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.analysis.declaredIngredients[0]").value("Water"))
                .andExpect(jsonPath("$.analysis.declaredIngredients[1]").value("NIACINAMIDE"))
                // 분석된 성분의 이름은 INCI 명, 없으면 원문이다.
                .andExpect(jsonPath("$.analysis.analyzedIngredients[0].inciName").value("Water"))
                .andExpect(jsonPath("$.analysis.analyzedIngredients[1].inciName").value("Niacinamide"))
                .andExpect(jsonPath("$.analysis.analyzedIngredients[1].safetyScore").value(1))
                // content(barrier_repair)는 표시용 이름이 되고, 설명은 그 이름으로도 찾아진다.
                .andExpect(jsonPath("$.analysis.effects[0].target").value("Barrier Repair"))
                .andExpect(jsonPath("$.analysis.effects[0].description").isNotEmpty())
                .andExpect(jsonPath("$.analysis.effects[0].compositeStrength").value("moderate"))
                .andExpect(jsonPath("$.analysis.effects[0].bestEvidenceLevel").value("clinical"))
                .andExpect(jsonPath("$.analysis.effects[0].contributingIngredients[0]").value("NIACINAMIDE"))
                // 상품 단위 요약값은 product_inci_analysis 와 함께 없어졌다(V1 과 같은 계약).
                .andExpect(jsonPath("$.analysis.overallSafetyScore").doesNotExist())
                .andExpect(jsonPath("$.analysis.inciCoverage").doesNotExist());
    }

    @Test
    @DisplayName("성분도 효능도 없는 상품은 analysis 가 null 이고 review_keywords 는 빈 배열이다")
    void detail_withoutAnalysis() throws Exception {
        mockMvc.perform(get("/api/v1/products/{id}", productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.analysis").isEmpty())
                .andExpect(jsonPath("$.review_keywords").isArray())
                .andExpect(jsonPath("$.review_keywords").isEmpty());
    }

    @Test
    @DisplayName("★ 리뷰 키워드는 배수(multiple)가 큰 순, 같으면 이름순으로 나온다")
    void detail_reviewKeywordsOrderedByMultiple() throws Exception {
        insertKeyword("soothing", 1.4);
        insertKeyword("moisturizing", 2.1);
        insertKeyword("calming", 1.4);

        mockMvc.perform(get("/api/v1/products/{id}", productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.review_keywords.length()").value(3))
                .andExpect(jsonPath("$.review_keywords[0].keyword").value("moisturizing"))
                .andExpect(jsonPath("$.review_keywords[0].multiple").value(2.1))
                .andExpect(jsonPath("$.review_keywords[1].keyword").value("calming"))
                .andExpect(jsonPath("$.review_keywords[2].keyword").value("soothing"));
    }

    private long insertIngredient(int inciOrder, String rawName, String inciName, Integer safetyScore) {
        return jdbc.queryForObject("""
                insert into product_ingredient (product_id, inci_order, raw_name, inci_name, safety_score, inci_found)
                values (?, ?, ?, ?, ?, ?) returning id
                """, Long.class, productId, inciOrder, rawName, inciName, safetyScore, inciName != null);
    }

    private void insertKeyword(String keyword, double multiple) {
        jdbc.update("insert into reviews_keyword (product_id, keyword, multiple) values (?, ?, ?)",
                productId, keyword, multiple);
    }
}
