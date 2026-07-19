package com.seoulection.recommendation.application;

import com.seoulection.recommendation.domain.entity.RecommendationBatchFeedback;
import com.seoulection.recommendation.domain.exception.RecommendationHistoryException;
import com.seoulection.recommendation.domain.repository.RecommendationBatchFeedbackRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RecommendationFeedbackService {

    private final RecommendationBatchFeedbackRepository repository;

    @Transactional
    public void submit(Long userId, UUID batchId, BigDecimal score) {
        Instant now = Instant.now();
        RecommendationBatchFeedback submitted = RecommendationBatchFeedback.create(
                batchId,
                score,
                now
        );

        if (!repository.existsBatchByIdAndUserId(batchId, userId)) {
            throw new RecommendationHistoryException(
                    RecommendationHistoryException.Reason.RECOMMENDATION_BATCH_NOT_FOUND,
                    "추천 배치를 찾을 수 없거나 접근 권한이 없음 batchId=" + batchId
            );
        }

        if (repository.findByBatchId(batchId).isPresent()) {
            throw new RecommendationHistoryException(
                    RecommendationHistoryException.Reason.FEEDBACK_ALREADY_SUBMITTED,
                    "이미 추천 피드백이 존재함 batchId=" + batchId
            );
        }

        repository.save(submitted);
    }
}
