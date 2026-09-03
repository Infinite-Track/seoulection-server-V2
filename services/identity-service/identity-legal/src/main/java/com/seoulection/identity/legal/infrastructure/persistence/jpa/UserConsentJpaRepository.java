package com.seoulection.identity.legal.infrastructure.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

interface UserConsentJpaRepository extends JpaRepository<UserConsentJpaEntity, Long> {

    @Modifying
    @Query(value = """
            insert into user_consent
                (user_id, consent_type, document_version, accepted_at, withdrawn_at, source)
            values
                (:userId, :consentType, :documentVersion, :acceptedAt, null, :source)
            on conflict (user_id, consent_type, document_version)
            do update set
                accepted_at = excluded.accepted_at,
                withdrawn_at = null,
                source = excluded.source
            """, nativeQuery = true)
    void accept(
            @Param("userId") Long userId,
            @Param("consentType") String consentType,
            @Param("documentVersion") String documentVersion,
            @Param("acceptedAt") Instant acceptedAt,
            @Param("source") String source
    );

    List<UserConsentJpaEntity> findByUserIdAndWithdrawnAtIsNull(Long userId);
}
