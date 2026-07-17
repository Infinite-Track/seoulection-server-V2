package com.seoulection.recommendation.infrastructure.persistence.jpa;

import com.seoulection.recommendation.domain.entity.RecommendationBatch;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "recommendation_batch",
        indexes = @Index(
                name = "idx_recommendation_batch_user_cursor",
                columnList = "user_id, recommended_at, batch_id"
        )
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecommendationBatchJpaEntity {

    @Id
    @Column(name = "batch_id", nullable = false)
    private UUID batchId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "skin_report_id", nullable = false)
    private Long skinReportId;

    @Column(name = "algorithm_version", nullable = false)
    private String algorithmVersion;

    @Column(name = "recommended_at", nullable = false, updatable = false)
    private Instant recommendedAt;

    private RecommendationBatchJpaEntity(RecommendationBatch batch) {
        this.batchId = batch.batchId();
        this.userId = batch.userId();
        this.skinReportId = batch.skinReportId();
        this.algorithmVersion = batch.algorithmVersion();
        this.recommendedAt = batch.recommendedAt();
    }

    static RecommendationBatchJpaEntity fromDomain(RecommendationBatch batch) {
        return new RecommendationBatchJpaEntity(batch);
    }

    RecommendationBatch toDomain() {
        return new RecommendationBatch(
                batchId,
                userId,
                skinReportId,
                algorithmVersion,
                recommendedAt
        );
    }
}
