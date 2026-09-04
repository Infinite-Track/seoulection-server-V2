package com.seoulection.identity.legal.domain;

import java.time.Instant;
import java.util.List;

public interface UserConsentRepository {

    void accept(Long userId, ConsentType type, String documentVersion,
                Instant acceptedAt, ConsentSource source);

    List<UserConsent> findActiveByUserId(Long userId);
}
