package com.seoulection.recommendation.infrastructure.persistence.jpa;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

interface RecommendationItemJpaRepository
        extends JpaRepository<RecommendationItemJpaEntity, Long> {

    Optional<RecommendationItemJpaEntity> findByIdAndUserId(Long id, Long userId);

    @Query("""
            select i
            from RecommendationItemJpaEntity i
            where i.userId = :userId
            order by i.recommendedAt desc, i.id desc
            """)
    List<RecommendationItemJpaEntity> findFirstPage(
            @Param("userId") Long userId,
            Pageable pageable
    );

    @Query("""
            select i
            from RecommendationItemJpaEntity i
            where i.userId = :userId
              and (i.recommendedAt < :recommendedAt
                   or (i.recommendedAt = :recommendedAt and i.id < :itemId))
            order by i.recommendedAt desc, i.id desc
            """)
    List<RecommendationItemJpaEntity> findNextPage(
            @Param("userId") Long userId,
            @Param("recommendedAt") Instant recommendedAt,
            @Param("itemId") Long itemId,
            Pageable pageable
    );
}
