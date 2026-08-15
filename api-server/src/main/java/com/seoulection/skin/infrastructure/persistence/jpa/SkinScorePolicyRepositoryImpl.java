package com.seoulection.skin.infrastructure.persistence.jpa;

import com.seoulection.skin.domain.entity.SkinScorePolicy;
import com.seoulection.skin.domain.repository.SkinScorePolicyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class SkinScorePolicyRepositoryImpl implements SkinScorePolicyRepository {
    private final SkinScorePolicyJpaRepository repository;

    @Override
    public List<SkinScorePolicy> findAll() {
        return repository.findAll().stream().map(SkinScorePolicyJpaEntity::toDomain).toList();
    }
}
