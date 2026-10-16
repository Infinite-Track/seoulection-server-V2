package com.seoulection.skin.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SkinAnalysisRequestJpaRepository extends JpaRepository<SkinAnalysisRequestJpaEntity, String> {
    Optional<SkinAnalysisRequestJpaEntity> findByRequestIdAndUserId(String requestId, Long userId);
}
