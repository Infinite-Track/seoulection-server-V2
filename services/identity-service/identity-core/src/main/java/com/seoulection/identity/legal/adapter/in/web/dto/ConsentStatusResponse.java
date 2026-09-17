package com.seoulection.identity.legal.adapter.in.web.dto;

import com.seoulection.identity.legal.application.dto.ConsentStatus;
import com.seoulection.identity.legal.domain.model.ConsentType;

/**
 * 동의 현황.
 *
 * <p>⚠️ {@code allRequiredForSkinAnalysis} 는 프론트와 <b>api-server(운영)의 {@code RestConsentGate}</b> 가 읽는다
 * (사용자 토큰으로 이 공개 API 를 부른다). 필드명·의미를 바꾸면 그쪽 분석이 전부 거부된다.
 * skin-service 는 2026-09-17 부터 내부 API({@code InternalSkinAnalysisConsentController})로 묻는다.
 * {@code notificationReceive} 는 선택 동의라 그 판정에 들어가지 않는다.
 */
public record ConsentStatusResponse(
        boolean ageOver14,
        boolean termsOfService,
        boolean privacyCollectionUse,
        boolean sensitiveInformationProcessing,
        boolean aiAnalysisDisclaimer,
        boolean notificationReceive,
        boolean allRequiredForSkinAnalysis
) {
    public static ConsentStatusResponse from(ConsentStatus status) {
        return new ConsentStatusResponse(
                status.accepted(ConsentType.AGE_OVER_14),
                status.accepted(ConsentType.TERMS_OF_SERVICE),
                status.accepted(ConsentType.PRIVACY_COLLECTION_USE),
                status.accepted(ConsentType.SENSITIVE_INFORMATION_PROCESSING),
                status.accepted(ConsentType.AI_ANALYSIS_DISCLAIMER),
                status.accepted(ConsentType.NOTIFICATION_RECEIVE),
                status.allRequiredForSkinAnalysis()
        );
    }
}
