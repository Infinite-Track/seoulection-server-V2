package com.seoulection.identity.legal.application;

import com.seoulection.common.security.UnauthenticatedException;
import com.seoulection.identity.legal.domain.ConsentSource;
import com.seoulection.identity.legal.domain.ConsentType;
import com.seoulection.identity.legal.domain.UserConsent;
import com.seoulection.identity.legal.domain.UserConsentRepository;
import com.seoulection.identity.user.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ConsentService {

    /**
     * 현재 화면에 노출하는 문서/문구 버전. 법률 문서나 요약 문구가 실질적으로 바뀌면
     * 해당 값도 올려야 기존 동의를 새 문서의 동의로 오인하지 않는다.
     */
    private static final Map<ConsentType, String> CURRENT_VERSIONS = Map.of(
            ConsentType.AGE_OVER_14, "2026-08-15-v1",
            ConsentType.TERMS_OF_SERVICE, "2026-08-15-v1",
            ConsentType.PRIVACY_COLLECTION_USE, "2026-08-15-v1",
            ConsentType.SENSITIVE_INFORMATION_PROCESSING, "2026-08-15-v1",
            ConsentType.AI_ANALYSIS_DISCLAIMER, "2026-08-15-v1"
    );

    public static final Set<ConsentType> SKIN_ANALYSIS_REQUIRED = Set.copyOf(EnumSet.allOf(ConsentType.class));

    private final UserConsentRepository consentRepository;
    private final UserRepository userRepository;

    @Transactional
    public ConsentStatus accept(Long userId, Set<ConsentType> types, ConsentSource source) {
        requireUser(userId);
        if (types == null || types.isEmpty()) {
            throw new IllegalArgumentException("Please select at least one consent item.");
        }

        Instant acceptedAt = Instant.now();
        types.forEach(type -> consentRepository.accept(
                userId, type, CURRENT_VERSIONS.get(type), acceptedAt, source));
        return status(userId);
    }

    @Transactional(readOnly = true)
    public ConsentStatus status(Long userId) {
        requireUser(userId);
        EnumMap<ConsentType, Boolean> accepted = new EnumMap<>(ConsentType.class);
        for (ConsentType type : ConsentType.values()) {
            accepted.put(type, false);
        }
        for (UserConsent consent : consentRepository.findActiveByUserId(userId)) {
            String currentVersion = CURRENT_VERSIONS.get(consent.type());
            if (currentVersion.equals(consent.documentVersion())) {
                accepted.put(consent.type(), true);
            }
        }
        return new ConsentStatus(Map.copyOf(accepted));
    }

    @Transactional(readOnly = true)
    public void requireSkinAnalysisConsents(Long userId) {
        ConsentStatus status = status(userId);
        EnumSet<ConsentType> missing = EnumSet.noneOf(ConsentType.class);
        for (ConsentType type : SKIN_ANALYSIS_REQUIRED) {
            if (!status.accepted(type)) missing.add(type);
        }
        if (!missing.isEmpty()) throw new ConsentRequiredException(missing);
    }

    private void requireUser(Long userId) {
        if (userId == null || userRepository.findById(userId).isEmpty()) {
            throw new UnauthenticatedException("Please sign in to continue.");
        }
    }
}
