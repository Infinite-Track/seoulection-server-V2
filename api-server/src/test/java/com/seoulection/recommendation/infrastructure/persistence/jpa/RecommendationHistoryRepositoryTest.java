package com.seoulection.recommendation.infrastructure.persistence.jpa;

import com.seoulection.TestcontainersConfiguration;
import com.seoulection.product.infrastructure.persistence.jpa.ProductCatalogJpaEntity;
import com.seoulection.product.infrastructure.persistence.jpa.ProductCatalogJpaRepository;
import com.seoulection.recommendation.domain.entity.RecommendationBatch;
import com.seoulection.recommendation.domain.entity.RecommendationBatchEntry;
import com.seoulection.recommendation.domain.entity.RecommendationBatchFeedback;
import com.seoulection.recommendation.domain.entity.RecommendationItem;
import com.seoulection.recommendation.domain.repository.RecommendationBatchFeedbackRepository;
import com.seoulection.recommendation.domain.repository.RecommendationHistoryRepository;
import com.seoulection.recommendation.domain.vo.RecommendationHistoryCursor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class RecommendationHistoryRepositoryTest {

    private static final UUID NEWEST_HIGH =
            UUID.fromString("550e8400-e29b-41d4-a716-446655440003");
    private static final UUID NEWEST_LOW =
            UUID.fromString("550e8400-e29b-41d4-a716-446655440002");
    private static final UUID OLDER =
            UUID.fromString("550e8400-e29b-41d4-a716-446655440001");

    @Autowired
    RecommendationHistoryRepository repository;

    @Autowired
    ProductCatalogJpaRepository productCatalogRepository;

    @Autowired
    RecommendationBatchFeedbackJpaRepository feedbackRepository;

    @Autowired
    RecommendationBatchFeedbackRepository feedbackDomainRepository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("사용자별 배치를 최신순 조회하고 상품 요약을 일괄 결합해 다음 커서로 넘긴다")
    void findBatchesByUserId_cursorPagination() {
        saveCatalog("product-1", "calming serum", 10L, "0.10000");
        saveCatalog("product-2", "cica cream", 25L, "0.24000");

        Instant newest = Instant.parse("2026-07-17T03:00:00Z");
        Instant older = Instant.parse("2026-07-16T03:00:00Z");
        saveBatch(1L, NEWEST_LOW, newest, List.of("product-1"));
        saveBatch(1L, NEWEST_HIGH, newest, List.of("product-2", "product-1"));
        saveBatch(1L, OLDER, older, List.of("product-1"));
        saveBatch(
                2L,
                UUID.fromString("550e8400-e29b-41d4-a716-446655440004"),
                Instant.parse("2026-07-18T03:00:00Z"),
                List.of("product-1")
        );

        List<RecommendationBatchEntry> first =
                repository.findBatchesByUserId(1L, null, 2);

        assertThat(first).extracting(entry -> entry.batch().batchId())
                .containsExactly(NEWEST_HIGH, NEWEST_LOW);
        assertThat(first.get(0).items()).extracting(entry -> entry.item().rank())
                .containsExactly(1, 2);
        assertThat(first.get(0).items().get(0).product().name())
                .isEqualTo("cica cream");
        assertThat(first.get(0).items().get(0).product().mentionCount())
                .isEqualTo(25L);
        assertThat(first.get(0).items().get(0).product().adRatio())
                .isEqualByComparingTo("0.24000");

        RecommendationBatch last = first.get(1).batch();
        List<RecommendationBatchEntry> next = repository.findBatchesByUserId(
                1L,
                new RecommendationHistoryCursor(last.recommendedAt(), last.batchId()),
                2
        );

        assertThat(next).hasSize(1);
        assertThat(next.get(0).batch().batchId()).isEqualTo(OLDER);
        assertThat(next).allMatch(entry -> entry.batch().userId().equals(1L));
    }

    @Test
    @DisplayName("배치 피드백은 0.5점 단위의 0~5점만 저장한다")
    void batchFeedback_scoreConstraint() {
        UUID validBatchId = UUID.fromString("550e8400-e29b-41d4-a716-446655440010");
        saveBatch(1L, validBatchId, Instant.parse("2026-07-17T03:00:00Z"), List.of());
        Instant now = Instant.parse("2026-07-17T04:00:00Z");
        feedbackRepository.saveAndFlush(RecommendationBatchFeedbackJpaEntity.fromDomain(
                RecommendationBatchFeedback.create(
                        validBatchId,
                        new BigDecimal("4.5"),
                        now
                )
        ));

        UUID invalidBatchId = UUID.fromString("550e8400-e29b-41d4-a716-446655440011");
        saveBatch(1L, invalidBatchId, Instant.parse("2026-07-17T03:01:00Z"), List.of());

        assertThatThrownBy(() -> jdbcTemplate.update("""
                        insert into recommendation_batch_feedback
                            (batch_id, score, created_at, updated_at)
                        values (?, ?, ?, ?)
                        """,
                invalidBatchId,
                new BigDecimal("4.7"),
                Timestamp.from(now),
                Timestamp.from(now)
        )).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("배치 소유자를 확인하고 같은 배치의 피드백 점수를 수정한다")
    void batchFeedback_saveAndUpdate() {
        UUID batchId = UUID.fromString("550e8400-e29b-41d4-a716-446655440012");
        saveBatch(1L, batchId, Instant.parse("2026-07-17T03:00:00Z"), List.of());
        Instant createdAt = Instant.parse("2026-07-17T04:00:00Z");

        assertThat(feedbackDomainRepository.existsBatchByIdAndUserId(batchId, 1L)).isTrue();
        assertThat(feedbackDomainRepository.existsBatchByIdAndUserId(batchId, 2L)).isFalse();

        RecommendationBatchFeedback feedback = RecommendationBatchFeedback.create(
                batchId,
                new BigDecimal("3.5"),
                createdAt
        );
        feedbackDomainRepository.save(feedback);
        feedbackDomainRepository.save(
                feedback.changeScore(
                        new BigDecimal("4.5"),
                        Instant.parse("2026-07-17T05:00:00Z")
                )
        );

        RecommendationBatchFeedback saved = feedbackDomainRepository.findByBatchId(batchId)
                .orElseThrow();
        assertThat(saved.score()).isEqualByComparingTo("4.5");
        assertThat(saved.createdAt()).isEqualTo(createdAt);
        assertThat(saved.updatedAt()).isEqualTo(Instant.parse("2026-07-17T05:00:00Z"));
    }

    private void saveCatalog(
            String id,
            String name,
            Long mentionCount,
            String adRatio
    ) {
        productCatalogRepository.saveAndFlush(ProductCatalogJpaEntity.create(
                id, name, "Serum", "P.CALM",
                "https://image/" + id + ".jpg",
                mentionCount, new BigDecimal(adRatio), new BigDecimal("19.99"),
                "상세에서만 사용하는 큰 본문", null
        ));
    }

    private void saveBatch(
            Long userId,
            UUID batchId,
            Instant recommendedAt,
            List<String> productIds
    ) {
        RecommendationBatch batch = new RecommendationBatch(
                batchId, userId, 11L, "v1", recommendedAt
        );
        List<RecommendationItem> items = java.util.stream.IntStream
                .range(0, productIds.size())
                .mapToObj(index -> new RecommendationItem(
                        null, batchId, productIds.get(index), index + 1,
                        "P.CALM", "Serum",
                        new BigDecimal("0.288"), new BigDecimal("0.036"),
                        List.of("water", "pores"), Map.of("match_score", 0.205)
                ))
                .toList();
        repository.save(batch, items);
    }
}
