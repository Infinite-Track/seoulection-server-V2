package com.seoulection.product.infrastructure.persistence.jpa;

import com.seoulection.TestcontainersConfiguration;
import com.seoulection.product.domain.entity.ProductEfficacyEffect;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class JpaProductEfficacyRepositoryTest {

    /** 이 DB 는 다른 테스트 클래스와 공유된다 — 다른 테스트가 쓸 일 없는 ID 를 쓴다(@Transactional 이라 끝나면 롤백된다). */
    private static final String PRODUCT_ID = "efficacy-test-product";
    private static final int EFFICACY_1 = 900_001;
    private static final int EFFICACY_2 = 900_002;

    @Autowired
    ProductEfficacyJpaRepository repository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    EntityManager entityManager;

    @Test
    @DisplayName("효능의 기여 성분을 연결 테이블에서 성분 순서대로 읽는다 — 한 성분이 여러 효능에 기여할 수 있다")
    void findAllByProductId_readsContributingIngredientsFromLinks() {
        jdbcTemplate.update("insert into products_catalog (id, name) values (?, ?)", PRODUCT_ID, "calming cream");
        insertIngredient(1, "WATER");
        long glycerin = insertIngredient(2, "GLYCERIN");
        long hyaluronicAcid = insertIngredient(5, "HYALURONIC ACID");
        insertEfficacy(EFFICACY_1, "hydration", 2);
        insertEfficacy(EFFICACY_2, "barrier_repair", 1);
        // 연결은 성분 순서와 반대로 넣는다 — 읽을 때 inci_order 로 정렬되는지 본다.
        link(hyaluronicAcid, EFFICACY_1);
        link(glycerin, EFFICACY_1);
        link(glycerin, EFFICACY_2);
        entityManager.clear();

        List<ProductEfficacyEffect> effects = repository.findAllByProductIdOrderByIdAsc(PRODUCT_ID).stream()
                .map(ProductEfficacyJpaEntity::toEffect)
                .toList();

        assertThat(effects).extracting(ProductEfficacyEffect::target)
                .containsExactly("Hydration", "Barrier Repair");
        assertThat(effects.get(0).contributingIngredients())
                .containsExactly("GLYCERIN", "HYALURONIC ACID");
        assertThat(effects.get(1).contributingIngredients())
                .containsExactly("GLYCERIN");
    }

    private long insertIngredient(int inciOrder, String rawName) {
        return jdbcTemplate.queryForObject(
                "insert into product_ingredient (product_id, inci_order, raw_name) values (?, ?, ?) returning id",
                Long.class, PRODUCT_ID, inciOrder, rawName);
    }

    private void insertEfficacy(int id, String content, int count) {
        jdbcTemplate.update("""
                        insert into product_efficacies (id, product_catalog_id, content, contributing_ingredient_count)
                        values (?, ?, ?, ?)
                        """,
                id, PRODUCT_ID, content, count);
    }

    private void link(long productIngredientId, int productEfficacyId) {
        jdbcTemplate.update(
                "insert into product_ingredient_efficacy (product_ingredient_id, product_efficacy_id) values (?, ?)",
                productIngredientId, productEfficacyId);
    }
}
