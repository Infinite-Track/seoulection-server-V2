package com.seoulection.recommendation.infrastructure.persistence.jpa;

import com.seoulection.recommendation.domain.entity.RecommendationBatchFeedback;
import com.seoulection.recommendation.domain.repository.RecommendationBatchFeedbackRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class RecommendationBatchFeedbackRepositoryImpl
        implements RecommendationBatchFeedbackRepository {

    private final RecommendationBatchJpaRepository batchRepository;
    private final RecommendationBatchFeedbackJpaRepository feedbackRepository;

    @Override
    public boolean existsBatchByIdAndUserId(UUID batchId, Long userId) {
        return batchRepository.existsByBatchIdAndUserId(batchId, userId);
    }

    @Override
    public Optional<RecommendationBatchFeedback> findByBatchId(UUID batchId) {
        return feedbackRepository.findById(batchId)
                .map(RecommendationBatchFeedbackJpaEntity::toDomain);
    }

    @Override
    public void save(RecommendationBatchFeedback feedback) {
        feedbackRepository.save(RecommendationBatchFeedbackJpaEntity.fromDomain(feedback));
    }
}
