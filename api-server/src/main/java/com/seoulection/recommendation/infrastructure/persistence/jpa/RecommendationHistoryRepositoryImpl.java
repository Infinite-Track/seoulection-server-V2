package com.seoulection.recommendation.infrastructure.persistence.jpa;

import com.seoulection.product.domain.entity.ProductCatalogSummary;
import com.seoulection.product.domain.repository.ProductCatalogRepository;
import com.seoulection.recommendation.domain.entity.RecommendationBatch;
import com.seoulection.recommendation.domain.entity.RecommendationBatchEntry;
import com.seoulection.recommendation.domain.entity.RecommendationItem;
import com.seoulection.recommendation.domain.entity.RecommendationItemEntry;
import com.seoulection.recommendation.domain.repository.RecommendationHistoryRepository;
import com.seoulection.recommendation.domain.vo.RecommendationHistoryCursor;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Repository
@RequiredArgsConstructor
public class RecommendationHistoryRepositoryImpl implements RecommendationHistoryRepository {

    private final RecommendationBatchJpaRepository batchRepository;
    private final RecommendationItemJpaRepository itemRepository;
    private final ProductCatalogRepository productCatalogRepository;

    @Override
    public void save(RecommendationBatch batch, List<RecommendationItem> items) {
        batchRepository.save(RecommendationBatchJpaEntity.fromDomain(batch));
        itemRepository.saveAll(
                items.stream()
                        .map(RecommendationItemJpaEntity::fromDomain)
                        .toList()
        );
    }

    @Override
    public List<RecommendationBatchEntry> findBatchesByUserId(
            Long userId,
            RecommendationHistoryCursor cursor,
            int limit
    ) {
        PageRequest page = PageRequest.of(0, limit);
        List<RecommendationBatch> batches = (cursor == null
                ? batchRepository.findFirstPage(userId, page)
                : batchRepository.findNextPage(
                        userId,
                        cursor.recommendedAt(),
                        cursor.batchId(),
                        page
                ))
                .stream()
                .map(RecommendationBatchJpaEntity::toDomain)
                .toList();

        if (batches.isEmpty()) {
            return List.of();
        }

        List<UUID> batchIds = batches.stream()
                .map(RecommendationBatch::batchId)
                .toList();
        List<RecommendationItem> items = itemRepository.findAllByBatchIds(batchIds)
                .stream()
                .map(RecommendationItemJpaEntity::toDomain)
                .toList();

        Map<String, ProductCatalogSummary> productsById = productCatalogRepository
                .findSummariesByIds(
                        items.stream()
                                .map(RecommendationItem::productId)
                                .distinct()
                                .toList()
                )
                .stream()
                .collect(Collectors.toMap(ProductCatalogSummary::id, Function.identity()));

        Map<UUID, List<RecommendationItemEntry>> itemsByBatchId = items.stream()
                .map(item -> new RecommendationItemEntry(
                        item,
                        productsById.get(item.productId())
                ))
                .collect(Collectors.groupingBy(
                        entry -> entry.item().batchId(),
                        LinkedHashMap::new,
                        Collectors.toList()
                ));

        return batches.stream()
                .map(batch -> new RecommendationBatchEntry(
                        batch,
                        itemsByBatchId.getOrDefault(batch.batchId(), List.of())
                ))
                .toList();
    }

    @Override
    public Optional<RecommendationItem> findOwnedItem(
            UUID batchId,
            Long userId,
            String productId
    ) {
        if (!batchRepository.existsByBatchIdAndUserId(batchId, userId)) {
            return Optional.empty();
        }
        return itemRepository.findByBatchIdAndProductId(batchId, productId)
                .map(RecommendationItemJpaEntity::toDomain);
    }

    @Override
    public Optional<RecommendationBatch> findOwnedBatch(UUID batchId, Long userId) {
        return batchRepository.findByBatchIdAndUserId(batchId, userId)
                .map(RecommendationBatchJpaEntity::toDomain);
    }
}
