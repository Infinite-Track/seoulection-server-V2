package com.seoulection.product.infrastructure.persistence.jpa;

import com.seoulection.TestcontainersConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 홈 Trending 의 출처(V1 #57) — ACTIVE 정책이 있으면 그 순위, 없으면 예전 수식.
 *
 * <p>네이티브 쿼리라 실제 스키마(V14 의 trending_policy·product_trending) 위에서 돌아야 한다(#26).
 * {@code @Transactional} 로 끝나면 롤백한다 — ACTIVE 정책은 DB 에 하나뿐이라(부분 유일 인덱스) 커밋하면 다른 테스트를 막는다.
 * 같은 이유로 공유 DB 에 남아 있을 수 있는 다른 테스트의 상품과 섞이지 않게, 결과에서 이 테스트의 상품만 골라 본다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class JpaTrendingPolicyQueryTest {

    private static final String PREFIX = "trend-test-";

    @Autowired
    ProductCatalogJpaRepository repository;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    @DisplayName("정책이 없으면 예전 수식으로 폴백한다 — 언급 수가 많은 상품이 앞선다")
    void withoutPolicy_fallsBackToMentionAndRecency() {
        insertProduct("low", 1);
        insertProduct("high", 5_000);
        insertProduct("mid", 50);

        assertThat(trendingIdsOfThisTest()).containsExactly(PREFIX + "high", PREFIX + "mid", PREFIX + "low");
    }

    @Test
    @DisplayName("★ ACTIVE 정책이 있으면 그 정책의 순위대로 나오고, 정책에 들지 못한 상품은 나오지 않는다")
    void withActivePolicy_usesPolicyRankAndExcludesUnranked() {
        insertProduct("low", 1);
        insertProduct("high", 5_000);
        insertProduct("unranked", 9_999);
        insertPolicy(7, "ACTIVE");
        // 언급 수와 반대로 순위를 준다 — 수식이 아니라 정책 순위를 따르는지 보려고.
        insertRank(7, "low", 1);
        insertRank(7, "high", 2);

        assertThat(trendingIdsOfThisTest()).containsExactly(PREFIX + "low", PREFIX + "high");
    }

    @Test
    @DisplayName("DRAFT·ARCHIVED 정책의 순위는 쓰지 않는다 — ACTIVE 가 없으면 폴백이다")
    void nonActivePolicy_isIgnored() {
        insertProduct("low", 1);
        insertProduct("high", 5_000);
        insertPolicy(8, "DRAFT");
        insertRank(8, "low", 1);

        assertThat(trendingIdsOfThisTest()).containsExactly(PREFIX + "high", PREFIX + "low");
    }

    private List<String> trendingIdsOfThisTest() {
        return repository.findTrending(1_000).stream()
                .map(entity -> entity.toSummary().id())
                .filter(id -> id.startsWith(PREFIX))
                .toList();
    }

    private void insertProduct(String name, long mentionCount) {
        String id = PREFIX + name;
        jdbc.update("insert into products_catalog (id, name, brand, category, mention_count) values (?, ?, 'Brand', 'Serum', ?)",
                id, name, mentionCount);
        // 최신성은 같게 둔다 — 순서가 언급 수(또는 정책 순위)로만 갈리게.
        jdbc.update("""
                insert into products_normalized (product_id, summarized_at,
                    acne, allergen_risk, blackhead, comedogenicity_risk, dark_circle, fragrance_risk, irritancy_risk,
                    melanin, oily_intensity, pores, pregnancy_risk, red_spot, rough, sensitivity,
                    skin_type_combination, skin_type_dry, skin_type_normal, skin_type_oily, water, wrinkle)
                values (?, timestamp with time zone '2026-01-01 00:00:00+00',
                    0,0,0,0,0,0,0, 0,0,0,0,0,0,0, 0,0,0,0,0,0)
                """, id);
    }

    private void insertPolicy(int version, String status) {
        jdbc.update("insert into trending_policy (version, status, criteria, max_products) values (?, ?, '{}'::jsonb, 10)",
                version, status);
    }

    private void insertRank(int policyVersion, String name, int rank) {
        jdbc.update("""
                insert into product_trending (product_id, policy_version, recent_period_days, recent_mention_count,
                    total_mention_count, criterion_scores, trending_score, rank)
                values (?, ?, 30, 0, 0, '{}'::jsonb, 0.5, ?)
                """, PREFIX + name, policyVersion, rank);
    }
}
