package com.seoulection.recommendation.domain.repository;

import com.seoulection.recommendation.domain.entity.RecommendationItem;
import com.seoulection.recommendation.domain.entity.RecommendationItemEntry;
import com.seoulection.recommendation.domain.vo.RecommendationHistoryCursor;

import java.util.List;
import java.util.Optional;

public interface RecommendationHistoryRepository {

    List<RecommendationItem> save(List<RecommendationItem> items);

    /** {@code limit}은 hasNext 판단을 위한 초과 1건을 포함할 수 있다. 상품 카탈로그 요약을 함께 조인한다. */
    List<RecommendationItemEntry> findItemsByUserId(
            Long userId,
            RecommendationHistoryCursor cursor,
            int limit
    );

    Optional<RecommendationItem> findOwnedItem(Long itemId, Long userId);
}
