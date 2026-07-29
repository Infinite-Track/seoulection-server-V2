package com.seoulection.recommendation.infrastructure.persistence.jpa;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface RecommendationBatchJpaRepository
        extends JpaRepository<RecommendationBatchJpaEntity, UUID> {

    boolean existsByBatchIdAndUserId(UUID batchId, Long userId);

    Optional<RecommendationBatchJpaEntity> findByBatchIdAndUserId(
            UUID batchId,
            Long userId
    );

    @Query("""
            select b
            from RecommendationBatchJpaEntity b
            where b.userId = :userId
            order by b.recommendedAt desc, b.batchId desc
            """)
    List<RecommendationBatchJpaEntity> findFirstPage(
            @Param("userId") Long userId,
            Pageable pageable
    );

    @Query("""
            select b
            from RecommendationBatchJpaEntity b
            where b.userId = :userId
              and (b.recommendedAt < :recommendedAt
                   or (b.recommendedAt = :recommendedAt and b.batchId < :batchId))
            order by b.recommendedAt desc, b.batchId desc
            """)
    List<RecommendationBatchJpaEntity> findNextPage(
            @Param("userId") Long userId,
            @Param("recommendedAt") Instant recommendedAt,
            @Param("batchId") UUID batchId,
            Pageable pageable
    );
}
