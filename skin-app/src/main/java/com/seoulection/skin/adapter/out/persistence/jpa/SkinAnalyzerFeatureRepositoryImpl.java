package com.seoulection.skin.adapter.out.persistence.jpa;

import com.seoulection.skin.application.port.out.SkinAnalyzerFeatureRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class SkinAnalyzerFeatureRepositoryImpl implements SkinAnalyzerFeatureRepository {

    private final SkinAnalyzerFeatureJpaRepository repository;

    @Override
    public List<String> findTrustedKeys(String analyzer) {
        return repository.findByAnalyzerOrderByFeatureKeyAsc(analyzer).stream()
                .map(SkinAnalyzerFeatureJpaEntity::featureKey)
                .toList();
    }
}
