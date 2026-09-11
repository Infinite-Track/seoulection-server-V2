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

    // 행을 지우지 않고 철회 시각만 찍는다 — 동의는 기록이 목적이다(likely-mistakes #18).
    // ⚠️ 네이티브 UPDATE 는 JPA 감사를 거치지 않으므로 updated_at 을 직접 채운다.
    @Modifying
    @Query(value = """
            update user_consent
            set withdrawn_at = :withdrawnAt,
                updated_at = :withdrawnAt
            where user_id = :userId
              and consent_type = :consentType
              and withdrawn_at is null
            """, nativeQuery = true)
    int withdraw(
            @Param("userId") Long userId,
            @Param("consentType") String consentType,
            @Param("withdrawnAt") Instant withdrawnAt
    );

    // 🔴 탈퇴 판정은 users.deleted_at 으로 한다. users 는 @SQLRestriction 으로 탈퇴 행을 숨기지만
    //    네이티브 쿼리에는 그 제한이 붙지 않으므로 여기서 직접 건다.
    @Query(value = """
            select distinct c.user_id
            from user_consent c
            join users u on u.id = c.user_id
            where c.consent_type = :consentType
              and c.document_version = :documentVersion
              and c.withdrawn_at is null
              and u.deleted_at is null
            order by c.user_id
            """, nativeQuery = true)
    List<Long> findActiveUserIdsConsentedTo(
            @Param("consentType") String consentType,
            @Param("documentVersion") String documentVersion
    );
}
