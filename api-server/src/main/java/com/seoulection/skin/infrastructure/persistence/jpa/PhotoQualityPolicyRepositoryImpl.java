package com.seoulection.skin.infrastructure.persistence.jpa;

import com.seoulection.skin.domain.entity.PhotoQualityPolicy;
import com.seoulection.skin.domain.repository.PhotoQualityPolicyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

/** 사진 품질 정책 포트의 JPA <b>어댑터</b>. */
@Repository
@RequiredArgsConstructor
public class PhotoQualityPolicyRepositoryImpl implements PhotoQualityPolicyRepository {

    private static final Long SINGLETON_ID = 1L;

    private final PhotoQualityPolicyJpaRepository jpaRepository;

    @Override
    public PhotoQualityPolicy find() {
        return jpaRepository.findById(SINGLETON_ID)
                .map(PhotoQualityPolicyJpaEntity::toDomain)
                .orElseGet(PhotoQualityPolicy::defaults);
    }
}
