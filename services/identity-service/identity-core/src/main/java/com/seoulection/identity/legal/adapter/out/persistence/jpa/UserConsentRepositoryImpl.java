package com.seoulection.identity.legal.adapter.out.persistence.jpa;

import com.seoulection.identity.legal.domain.model.ConsentSource;
import com.seoulection.identity.legal.domain.model.ConsentType;
import com.seoulection.identity.legal.domain.model.UserConsent;
import com.seoulection.identity.legal.application.port.out.UserConsentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class UserConsentRepositoryImpl implements UserConsentRepository {

    private final UserConsentJpaRepository jpaRepository;

    @Override
    public void accept(Long userId, ConsentType type, String documentVersion,
                       Instant acceptedAt, ConsentSource source) {
        jpaRepository.accept(userId, type.name(), documentVersion, acceptedAt, source.name());
    }

    @Override
    public List<UserConsent> findActiveByUserId(Long userId) {
        return jpaRepository.findByUserIdAndWithdrawnAtIsNull(userId).stream()
                .map(UserConsentJpaEntity::toDomain)
                .toList();
    }

    @Override
    public int withdraw(Long userId, ConsentType type, Instant withdrawnAt) {
        return jpaRepository.withdraw(userId, type.name(), withdrawnAt);
    }

    @Override
    public List<Long> findActiveUserIdsConsentedTo(ConsentType type, String documentVersion) {
        return List.copyOf(jpaRepository.findActiveUserIdsConsentedTo(type.name(), documentVersion));
    }
}
