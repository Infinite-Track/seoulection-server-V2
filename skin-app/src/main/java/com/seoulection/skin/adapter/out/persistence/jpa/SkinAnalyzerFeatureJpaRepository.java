package com.seoulection.skin.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SkinAnalyzerFeatureJpaRepository
        extends JpaRepository<SkinAnalyzerFeatureJpaEntity, SkinAnalyzerFeatureJpaEntity.Key> {

    List<SkinAnalyzerFeatureJpaEntity> findByAnalyzerOrderByFeatureKeyAsc(String analyzer);
}
