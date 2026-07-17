package com.seoulection.recommendation.domain.entity;

import com.seoulection.recommendation.domain.exception.RecommendationHistoryException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** 현재 UI에서 추천 5개 묶음 전체에 남기는 피드백. */
public final class RecommendationBatchFeedback {

    private static final BigDecimal MIN_SCORE = BigDecimal.ZERO;
    private static final BigDecimal MAX_SCORE = new BigDecimal("5.0");
    private static final BigDecimal SCORE_STEP = new BigDecimal("0.5");

    private final UUID batchId;
    private final BigDecimal score;
    private final Instant createdAt;
    private final Instant updatedAt;

    private RecommendationBatchFeedback(
            UUID batchId,
            BigDecimal score,
            Instant createdAt,
            Instant updatedAt
    ) {
        this.batchId = Objects.requireNonNull(batchId);
        this.score = validateScore(score);
        this.createdAt = Objects.requireNonNull(createdAt);
        this.updatedAt = Objects.requireNonNull(updatedAt);
    }

    public static RecommendationBatchFeedback create(
            UUID batchId,
            BigDecimal score,
            Instant now
    ) {
        return new RecommendationBatchFeedback(batchId, score, now, now);
    }

    public static RecommendationBatchFeedback restore(
            UUID batchId,
            BigDecimal score,
            Instant createdAt,
            Instant updatedAt
    ) {
        return new RecommendationBatchFeedback(batchId, score, createdAt, updatedAt);
    }

    public RecommendationBatchFeedback changeScore(BigDecimal score, Instant now) {
        return new RecommendationBatchFeedback(batchId, score, createdAt, now);
    }

    private static BigDecimal validateScore(BigDecimal score) {
        if (score == null
                || score.compareTo(MIN_SCORE) < 0
                || score.compareTo(MAX_SCORE) > 0
                || score.remainder(SCORE_STEP).compareTo(BigDecimal.ZERO) != 0) {
            throw new RecommendationHistoryException(
                    RecommendationHistoryException.Reason.INVALID_FEEDBACK_SCORE,
                    "유효하지 않은 추천 피드백 점수 score=" + score
            );
        }
        return score;
    }

    public UUID batchId() {
        return batchId;
    }

    public BigDecimal score() {
        return score;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
