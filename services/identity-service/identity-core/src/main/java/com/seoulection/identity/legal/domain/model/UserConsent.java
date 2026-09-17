package com.seoulection.identity.legal.domain.model;

import java.time.Instant;

/** 문서 버전까지 포함한 사용자 동의 이력. */
public record  UserConsent(
        Long id,
        Long userId,
        ConsentType type,
        String documentVersion,
        Instant acceptedAt,
        Instant withdrawnAt,
        ConsentSource source
) {
    public boolean active() {
        return withdrawnAt == null;
    }
}
