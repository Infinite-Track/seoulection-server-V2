package com.seoulection.identity.legal.application.service;

import com.seoulection.identity.legal.application.port.in.AcceptConsentUseCase;
import com.seoulection.identity.legal.application.port.in.CheckSkinAnalysisConsentUseCase;
import com.seoulection.identity.legal.application.port.in.FindNotifiableUsersUseCase;
import com.seoulection.identity.legal.application.port.in.GetConsentStatusUseCase;
import com.seoulection.identity.legal.application.port.in.WithdrawConsentUseCase;
import com.seoulection.identity.legal.application.dto.ConsentStatus;
import com.seoulection.identity.legal.domain.exception.ConsentRequiredException;
import com.seoulection.configuration.security.UnauthenticatedException;
import com.seoulection.identity.legal.domain.exception.ConsentNotWithdrawableException;
import com.seoulection.identity.legal.domain.model.ConsentPolicy;
import com.seoulection.identity.legal.domain.model.ConsentSource;
import com.seoulection.identity.legal.domain.model.ConsentType;
import com.seoulection.identity.legal.domain.model.UserConsent;
import com.seoulection.identity.legal.application.port.out.UserConsentRepository;
import com.seoulection.identity.user.application.port.out.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ConsentService implements AcceptConsentUseCase, GetConsentStatusUseCase,
        WithdrawConsentUseCase, FindNotifiableUsersUseCase, CheckSkinAnalysisConsentUseCase {

    /**
     * 현재 화면에 노출하는 문서/문구 버전. 법률 문서나 요약 문구가 실질적으로 바뀌면
     * 해당 값도 올려야 기존 동의를 새 문서의 동의로 오인하지 않는다.
     */
    private static final Map<ConsentType, String> CURRENT_VERSIONS = Map.of(
            ConsentType.AGE_OVER_14, "2026-08-15-v1",
            ConsentType.TERMS_OF_SERVICE, "2026-08-15-v1",
            ConsentType.PRIVACY_COLLECTION_USE, "2026-08-15-v1",
            ConsentType.SENSITIVE_INFORMATION_PROCESSING, "2026-08-15-v1",
            ConsentType.AI_ANALYSIS_DISCLAIMER, "2026-08-15-v1",
            ConsentType.NOTIFICATION_RECEIVE, "2026-09-11-v1"
    );

    static {
        // 🔴 버전이 없는 항목은 accept 에서 null 버전 insert(제약 위반), status 에서 NPE 가 된다 —
        //    둘 다 요청 시점의 500 이다. 항목을 추가하고 여기를 빠뜨리면 기동 자체를 실패시킨다.
        EnumSet<ConsentType> unversioned = EnumSet.allOf(ConsentType.class);
        unversioned.removeAll(CURRENT_VERSIONS.keySet());
        if (!unversioned.isEmpty()) {
            throw new IllegalStateException("Consent types without a current document version: " + unversioned);
        }
    }


    private final UserConsentRepository consentRepository;
    private final UserRepository userRepository;

    @Transactional
    @Override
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

    /** 없는 사용자는 false — {@link #status} 와 달리 401 을 던지지 않는다(호출자가 서비스다). */
    @Override
    @Transactional(readOnly = true)
    public boolean allRequiredForSkinAnalysis(Long userId) {
        if (userId == null || userRepository.findById(userId).isEmpty()) {
            return false;
        }
        return status(userId).allRequiredForSkinAnalysis();
    }

    @Transactional(readOnly = true)
    @Override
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
        for (ConsentType type : ConsentPolicy.SKIN_ANALYSIS_REQUIRED) {
            if (!status.accepted(type)) missing.add(type);
        }
        if (!missing.isEmpty()) throw new ConsentRequiredException(missing);
    }

    /**
     * 선택 동의를 철회한다. 필수 동의는 개별 철회를 받지 않는다(400).
     *
     * <p>멱등이다 — 이미 철회했거나 동의한 적이 없어도 성공으로 본다. 결과 상태("동의 없음")가 같기 때문이다.
     * 재동의는 {@link #accept} 가 같은 버전의 행을 되살리는 것으로 처리된다.
     */
    @Transactional
    @Override
    public void withdraw(Long userId, ConsentType type) {
        requireUser(userId);
        if (!type.withdrawable()) {
            throw new ConsentNotWithdrawableException(type);
        }
        consentRepository.withdraw(userId, type, Instant.now());
    }

    /**
     * 알림을 받을 사용자 — <b>현재 버전</b>의 알림 수신 동의가 살아 있고 탈퇴하지 않은 사용자.
     *
     * <p>⚠️ 현재 버전만 센다. {@link #status} 가 옛 버전 동의를 "동의 안 함"으로 보여주므로, 여기서 옛 버전을
     * 세면 화면은 꺼져 있는데 알림은 가는 상태가 된다. 문구가 바뀌어 버전을 올리면 재동의 전까지 발송 대상에서 빠진다.
     */
    @Transactional(readOnly = true)
    @Override
    public List<Long> notifiableUserIds() {
        return consentRepository.findActiveUserIdsConsentedTo(
                ConsentType.NOTIFICATION_RECEIVE, CURRENT_VERSIONS.get(ConsentType.NOTIFICATION_RECEIVE));
    }

    private void requireUser(Long userId) {
        if (userId == null || userRepository.findById(userId).isEmpty()) {
            throw new UnauthenticatedException("Please sign in to continue.");
        }
    }
}
