package com.seoulection.identity.legal.presentation.dto;

import com.seoulection.identity.legal.application.ConsentStatus;
import com.seoulection.identity.legal.domain.ConsentType;

public record ConsentStatusResponse(
        boolean ageOver14,
        boolean termsOfService,
        boolean privacyCollectionUse,
        boolean sensitiveInformationProcessing,
        boolean aiAnalysisDisclaimer,
        boolean allRequiredForSkinAnalysis
) {
    public static ConsentStatusResponse from(ConsentStatus status) {
        return new ConsentStatusResponse(
                status.accepted(ConsentType.AGE_OVER_14),
                status.accepted(ConsentType.TERMS_OF_SERVICE),
                status.accepted(ConsentType.PRIVACY_COLLECTION_USE),
                status.accepted(ConsentType.SENSITIVE_INFORMATION_PROCESSING),
                status.accepted(ConsentType.AI_ANALYSIS_DISCLAIMER),
                status.allRequiredForSkinAnalysis()
        );
    }
}
