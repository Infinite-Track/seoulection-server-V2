package com.seoulection.recommendation.domain.repository;

import com.seoulection.recommendation.domain.entity.RecommendationBatchFeedback;

import java.util.Optional;
import java.util.UUID;

public interface RecommendationBatchFeedbackRepository {

    boolean existsBatchByIdAndUserId(UUID batchId, Long userId);

    Optional<RecommendationBatchFeedback> findByBatchId(UUID batchId);

    void save(RecommendationBatchFeedback feedback);
}
