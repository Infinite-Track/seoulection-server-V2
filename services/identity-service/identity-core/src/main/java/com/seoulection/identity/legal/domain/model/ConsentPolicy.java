package com.seoulection.identity.legal.domain.model;

import java.util.Set;

/**
 * 동의 정책 — 어떤 기능이 어떤 동의를 요구하는가.
 *
 * <p>2026-09-17 {@code ConsentService} 에서 도메인으로 내렸다. 결과 DTO({@code ConsentStatus})도 이 목록을 읽는데,
 * 서비스에 두면 dto → service 로 의존이 거꾸로 선다.
 */
public final class ConsentPolicy {

    /**
     * 피부 분석에 필요한 동의 — <b>명시 목록</b>이다.
     *
     * <p>🔴 {@code EnumSet.allOf(ConsentType.class)} 로 되돌리지 말 것. 선택 항목(알림 수신 등)이 추가되는 순간
     * 피부 분석이 그것까지 요구하게 된다. skin-service 가 {@code allRequiredForSkinAnalysis} 를 읽어
     * fail-closed 로 판정하므로, 그러면 <b>기존 사용자의 분석이 전부 거부된다.</b>
     */
    public static final Set<ConsentType> SKIN_ANALYSIS_REQUIRED = Set.of(
            ConsentType.AGE_OVER_14,
            ConsentType.TERMS_OF_SERVICE,
            ConsentType.PRIVACY_COLLECTION_USE,
            ConsentType.SENSITIVE_INFORMATION_PROCESSING,
            ConsentType.AI_ANALYSIS_DISCLAIMER
    );

    private ConsentPolicy() {
    }
}
