package com.seoulection.recommendation.infrastructure.persistence.jpa;

import com.seoulection.product.domain.entity.ProductCatalogSummary;
import com.seoulection.product.domain.repository.ProductCatalogRepository;
import com.seoulection.recommendation.domain.entity.RecommendationItem;
import com.seoulection.recommendation.domain.entity.RecommendationItemEntry;
import com.seoulection.recommendation.domain.repository.RecommendationHistoryRepository;
import com.seoulection.recommendation.domain.vo.RecommendationHistoryCursor;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Repository
@RequiredArgsConstructor
public class RecommendationHistoryRepositoryImpl implements RecommendationHistoryRepository {

    private final RecommendationItemJpaRepository itemRepository;
    private final ProductCatalogRepository productCatalogRepository;

    @Override
    public List<RecommendationItem> save(List<RecommendationItem> items) {
        return itemRepository.saveAll(
                items.stream()
                        .map(RecommendationItemJpaEntity::fromDomain)
                        .toList()
        ).stream()
                .map(RecommendationItemJpaEntity::toDomain)
                .toList();
    }

    @Override
    public List<RecommendationItemEntry> findItemsByUserId(
            Long userId,
            RecommendationHistoryCursor cursor,
            int limit
    ) {
        PageRequest page = PageRequest.of(0, limit);
        List<RecommendationItem> items = (cursor == null
                ? itemRepository.findFirstPage(userId, page)
                : itemRepository.findNextPage(
                        userId,
                        cursor.recommendedAt(),
                        cursor.itemId(),
                        page
                ))
                .stream()
                .map(RecommendationItemJpaEntity::toDomain)
                .toList();

        if (items.isEmpty()) {
            return List.of();
        }

        java.util.Map<String, ProductCatalogSummary> productsById = productCatalogRepository
                .findSummariesByIds(
                        items.stream()
                                .map(RecommendationItem::productId)
                                .distinct()
                                .toList()
                )
                .stream()
                .collect(Collectors.toMap(ProductCatalogSummary::id, Function.identity()));

        return items.stream()
                .map(item -> new RecommendationItemEntry(item, productsById.get(item.productId())))
                .toList();
    }

    @Override
    public Optional<RecommendationItem> findOwnedItem(Long itemId, Long userId) {
        return itemRepository.findByIdAndUserId(itemId, userId)
                .map(RecommendationItemJpaEntity::toDomain);
    }
}
