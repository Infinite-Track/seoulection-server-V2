package com.seoulection.recommendation.infrastructure.persistence.jpa;

import com.seoulection.recommendation.domain.entity.RecommendationBatchFeedback;
import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "recommendation_batch_feedback",
        check = @CheckConstraint(
                name = "ck_recommendation_batch_feedback_score",
                constraint = "score >= 0 and score <= 5 and mod(score * 10, 5) = 0"
        )
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecommendationBatchFeedbackJpaEntity {

    @Id
    @Column(name = "batch_id", nullable = false)
    private UUID batchId;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "batch_id",
            insertable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_recommendation_batch_feedback_batch")
    )
    private RecommendationBatchJpaEntity batch;

    @Column(precision = 2, scale = 1, nullable = false)
    private BigDecimal score;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    private RecommendationBatchFeedbackJpaEntity(RecommendationBatchFeedback feedback) {
        this.batchId = feedback.batchId();
        this.score = feedback.score();
        this.createdAt = feedback.createdAt();
        this.updatedAt = feedback.updatedAt();
    }

    static RecommendationBatchFeedbackJpaEntity fromDomain(
            RecommendationBatchFeedback feedback
    ) {
        return new RecommendationBatchFeedbackJpaEntity(feedback);
    }

    RecommendationBatchFeedback toDomain() {
        return RecommendationBatchFeedback.restore(
                batchId,
                score,
                createdAt,
                updatedAt
        );
    }
}
