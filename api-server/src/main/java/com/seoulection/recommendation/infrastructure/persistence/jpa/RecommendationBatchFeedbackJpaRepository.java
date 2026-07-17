package com.seoulection.recommendation.infrastructure.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

interface RecommendationBatchFeedbackJpaRepository
        extends JpaRepository<RecommendationBatchFeedbackJpaEntity, UUID> {
}
