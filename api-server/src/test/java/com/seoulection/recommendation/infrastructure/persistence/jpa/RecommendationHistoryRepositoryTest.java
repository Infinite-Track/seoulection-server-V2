package com.seoulection.recommendation.infrastructure.persistence.jpa;

import com.seoulection.TestcontainersConfiguration;
import com.seoulection.product.infrastructure.persistence.jpa.ProductCatalogJpaEntity;
import com.seoulection.product.infrastructure.persistence.jpa.ProductCatalogJpaRepository;
import com.seoulection.recommendation.domain.entity.RecommendationItem;
import com.seoulection.recommendation.domain.entity.RecommendationItemEntry;
import com.seoulection.recommendation.domain.repository.RecommendationHistoryRepository;
import com.seoulection.recommendation.domain.vo.RecommendationHistoryCursor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class RecommendationHistoryRepositoryTest {

    @Autowired
    RecommendationHistoryRepository repository;

    @Autowired
    ProductCatalogJpaRepository productCatalogRepository;

    @Test
    @DisplayName("사용자별 추천 item을 최신순(동일 시각이면 id 역순)으로 조회하고 " +
            "상품 요약을 일괄 결합해 다음 커서로 넘긴다")
    void findItemsByUserId_cursorPagination() {
        saveCatalog("product-1", "calming serum", 10L, "0.10000");
        saveCatalog("product-2", "cica cream", 25L, "0.24000");

        Instant newest = Instant.parse("2026-07-17T03:00:00Z");
        Instant older = Instant.parse("2026-07-16T03:00:00Z");

        // 같은 시각(newest)에 먼저 저장된 것보다, 나중에 저장된(=id가 더 큰) 쪽이 먼저 나와야 한다.
        RecommendationItem lowerIdAtNewest = saveItem(1L, "product-1", newest, 1);
        RecommendationItem higherIdAtNewest = saveItem(1L, "product-2", newest, 1);
        RecommendationItem olderItem = saveItem(1L, "product-1", older, 1);
        saveItem(2L, "product-1", Instant.parse("2026-07-18T03:00:00Z"), 1);

        List<RecommendationItemEntry> first = repository.findItemsByUserId(1L, null, 2);

        assertThat(first).extracting(entry -> entry.item().id())
                .containsExactly(higherIdAtNewest.id(), lowerIdAtNewest.id());
        assertThat(first.get(0).product().name()).isEqualTo("cica cream");
        assertThat(first.get(0).product().mentionCount()).isEqualTo(25L);
        assertThat(first.get(0).product().adRatio()).isEqualByComparingTo("0.24000");

        RecommendationItem last = first.get(1).item();
        List<RecommendationItemEntry> next = repository.findItemsByUserId(
                1L,
                new RecommendationHistoryCursor(last.recommendedAt(), last.id()),
                2
        );

        assertThat(next).hasSize(1);
        assertThat(next.get(0).item().id()).isEqualTo(olderItem.id());
        assertThat(next).allMatch(entry -> entry.item().userId().equals(1L));
    }

    @Test
    @DisplayName("소유자가 다른 item은 조회할 수 없다")
    void findOwnedItem_ownershipCheck() {
        RecommendationItem item = saveItem(1L, "product-1", Instant.parse("2026-07-17T03:00:00Z"), 1);

        assertThat(repository.findOwnedItem(item.id(), 1L)).isPresent();
        assertThat(repository.findOwnedItem(item.id(), 2L)).isEmpty();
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

    private RecommendationItem saveItem(
            Long userId,
            String productId,
            Instant recommendedAt,
            int rank
    ) {
        RecommendationItem item = new RecommendationItem(
                null, userId, 11L, "v1", recommendedAt,
                productId, rank, "P.CALM", "Serum",
                new BigDecimal("0.288"), new BigDecimal("0.036"),
                List.of("water", "pores"), Map.of("match_score", 0.205)
        );
        return repository.save(List.of(item)).get(0);
    }
}
