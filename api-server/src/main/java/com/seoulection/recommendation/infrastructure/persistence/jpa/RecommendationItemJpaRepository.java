package com.seoulection.recommendation.infrastructure.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface RecommendationItemJpaRepository
        extends JpaRepository<RecommendationItemJpaEntity, Long> {

    @Query("""
            select i
            from RecommendationItemJpaEntity i
            where i.batchId in :batchIds
            order by i.batchId, i.rank
            """)
    List<RecommendationItemJpaEntity> findAllByBatchIds(
            @Param("batchIds") Collection<UUID> batchIds
    );

    Optional<RecommendationItemJpaEntity> findByBatchIdAndProductId(
            UUID batchId,
            String productId
    );
}
