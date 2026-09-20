package com.seoulection.identity.legal.adapter.out.persistence.jpa;

import com.seoulection.configuration.persistence.BaseEntity;

import com.seoulection.identity.legal.domain.model.ConsentSource;
import com.seoulection.identity.legal.domain.model.ConsentType;
import com.seoulection.identity.legal.domain.model.UserConsent;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "user_consent")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class UserConsentJpaEntity extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "consent_type", nullable = false, length = 64)
    private ConsentType type;

    @Column(name = "document_version", nullable = false, length = 32)
    private String documentVersion;

    @Column(name = "accepted_at", nullable = false)
    private Instant acceptedAt;

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 32)
    private ConsentSource source;

    UserConsent toDomain() {
        return new UserConsent(id, userId, type, documentVersion, acceptedAt, withdrawnAt, source);
    }
}
