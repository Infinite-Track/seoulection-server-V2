package com.seoulection.recommendation.domain.repository;

import com.seoulection.recommendation.domain.entity.RecommendationBatch;
import com.seoulection.recommendation.domain.entity.RecommendationBatchEntry;
import com.seoulection.recommendation.domain.entity.RecommendationItem;
import com.seoulection.recommendation.domain.vo.RecommendationHistoryCursor;

import java.util.List;

public interface RecommendationHistoryRepository {

    void save(RecommendationBatch batch, List<RecommendationItem> items);

    /** {@code limit}은 hasNext 판단을 위한 초과 1건을 포함할 수 있다. */
    List<RecommendationBatchEntry> findBatchesByUserId(
            Long userId,
            RecommendationHistoryCursor cursor,
            int limit
    );
}
