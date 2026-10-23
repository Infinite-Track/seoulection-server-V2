package com.seoulection.survey.adapter.out.persistence.jpa;

import com.seoulection.survey.application.port.out.SkinTypeRuleRepository;
import com.seoulection.survey.domain.entity.SkinTypeRule;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class SkinTypeRuleRepositoryImpl implements SkinTypeRuleRepository {

    private static final short SINGLETON_ID = 1;

    private final SkinTypeRuleJpaRepository repository;

    @Override
    public Optional<SkinTypeRule> find() {
        return repository.findById(SINGLETON_ID).map(SkinTypeRuleJpaEntity::toDomain);
    }
}
