package com.seoulection.recommendation.application;

import com.seoulection.product.application.dto.FeatureContributionResult;
import com.seoulection.product.application.dto.ProductScoreResult;
import com.seoulection.recommendation.application.dto.RecommendationHistoryPageResult;
import com.seoulection.product.domain.entity.ProductCatalogSummary;
import com.seoulection.recommendation.domain.entity.RecommendationBatch;
import com.seoulection.recommendation.domain.entity.RecommendationBatchEntry;
import com.seoulection.recommendation.domain.entity.RecommendationItem;
import com.seoulection.recommendation.domain.entity.RecommendationItemEntry;
import com.seoulection.recommendation.domain.exception.RecommendationHistoryException;
import com.seoulection.recommendation.domain.repository.RecommendationHistoryRepository;
import com.seoulection.recommendation.domain.vo.RecommendationHistoryCursor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class RecommendationHistoryServiceTest {

    @Mock
    RecommendationHistoryRepository repository;

    RecommendationHistoryCursorCodec cursorCodec;
    RecommendationHistoryService service;

    @BeforeEach
    void setUp() {
        cursorCodec = new RecommendationHistoryCursorCodec();
        service = new RecommendationHistoryService(repository, cursorCodec, "v-test");
    }

    @Test
    @DisplayName("추천 결과를 하나의 배치와 순서가 있는 아이템 스냅샷으로 기록한다")
    @SuppressWarnings("unchecked")
    void record() {
        ProductScoreResult first = product("product-1", 0.288425, 0.036);
        ProductScoreResult second = product("product-2", 0.25, 0.018);
        UUID batchId = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");

        service.record(
                batchId,
                7L,
                11L,
                "v2",
                List.of(first, second)
        );

        ArgumentCaptor<RecommendationBatch> batchCaptor =
                ArgumentCaptor.forClass(RecommendationBatch.class);
        ArgumentCaptor<List<RecommendationItem>> itemsCaptor =
                ArgumentCaptor.forClass(List.class);
        then(repository).should().save(batchCaptor.capture(), itemsCaptor.capture());

        RecommendationBatch batch = batchCaptor.getValue();
        List<RecommendationItem> items = itemsCaptor.getValue();
        assertThat(batch.userId()).isEqualTo(7L);
        assertThat(batch.skinReportId()).isEqualTo(11L);
        assertThat(batch.algorithmVersion()).isEqualTo("v2");
        assertThat(batch.batchId()).isEqualTo(batchId);
        assertThat(batch.recommendedAt()).isNotNull();
        assertThat(items).extracting(RecommendationItem::rank).containsExactly(1, 2);
        assertThat(items).allMatch(item -> item.batchId().equals(batch.batchId()));
        assertThat(items.get(0).productId()).isEqualTo("product-1");
        assertThat(items.get(0).finalScore()).isEqualByComparingTo("0.288");
        assertThat(items.get(0).riskScore()).isEqualByComparingTo("0.036");
        assertThat(items.get(0).scoreDetail())
                .containsEntry("cosine_similarity", 0.631996);
    }

    @Test
    @DisplayName("size보다 한 배치를 더 조회해 다음 커서를 만든다")
    void getHistory_hasNext() {
        UUID firstId = UUID.fromString("550e8400-e29b-41d4-a716-446655440030");
        UUID secondId = UUID.fromString("550e8400-e29b-41d4-a716-446655440029");
        UUID thirdId = UUID.fromString("550e8400-e29b-41d4-a716-446655440028");
        List<RecommendationBatchEntry> fetched = List.of(
                entry(firstId, "2026-07-17T03:00:00Z"),
                entry(secondId, "2026-07-17T03:00:00Z"),
                entry(thirdId, "2026-07-16T03:00:00Z")
        );
        given(repository.findBatchesByUserId(7L, null, 3)).willReturn(fetched);

        RecommendationHistoryPageResult result = service.getHistory(7L, null, 2);

        assertThat(result.batches()).hasSize(2);
        assertThat(result.batches().get(0).items().get(0).mentionCount()).isEqualTo(10L);
        assertThat(result.batches().get(0).items().get(0).adRatio())
                .isEqualByComparingTo("0.1");
        assertThat(result.hasNext()).isTrue();
        assertThat(cursorCodec.decode(result.nextCursor())).isEqualTo(
                new RecommendationHistoryCursor(
                        Instant.parse("2026-07-17T03:00:00Z"),
                        secondId
                )
        );
    }

    @Test
    @DisplayName("페이지 크기는 최대 50개까지만 허용한다")
    void getHistory_invalidSize() {
        assertThatThrownBy(() -> service.getHistory(7L, null, 51))
                .isInstanceOf(RecommendationHistoryException.class)
                .extracting(e -> ((RecommendationHistoryException) e).reason())
                .isEqualTo(RecommendationHistoryException.Reason.INVALID_PAGE_SIZE);
    }

    private RecommendationBatchEntry entry(UUID batchId, String recommendedAt) {
        RecommendationBatch batch = new RecommendationBatch(
                batchId, 7L, 11L, "v-test", Instant.parse(recommendedAt)
        );
        RecommendationItem item = new RecommendationItem(
                1L, batchId, "product-1", 1, "brand", "category",
                new BigDecimal("0.288"), new BigDecimal("0.036"),
                List.of("water"), Map.of("match_score", 0.2)
        );
        ProductCatalogSummary product = new ProductCatalogSummary(
                "product-1", "product name", "category", "brand",
                "https://image", 10L, new BigDecimal("0.1"), new BigDecimal("19.99")
        );
        return new RecommendationBatchEntry(
                batch,
                List.of(new RecommendationItemEntry(item, product))
        );
    }

    private ProductScoreResult product(String productId, double finalScore, double riskPenalty) {
        return new ProductScoreResult(
                productId, "serum", "brand", "Serum", "https://image", finalScore,
                0.205206, 1.234, 0.631996, 0.324696, 1.0, riskPenalty,
                false, List.of(), List.of("water", "pores"),
                List.of(new FeatureContributionResult(
                        "water",
                        0.8,
                        List.of("hydration")
                ))
        );
    }
}
