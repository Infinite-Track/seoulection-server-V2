package com.seoulection.identity.legal.application;

import com.seoulection.identity.legal.domain.ConsentType;

import java.util.Map;

public record ConsentStatus(Map<ConsentType, Boolean> accepted) {

    public boolean accepted(ConsentType type) {
        return Boolean.TRUE.equals(accepted.get(type));
    }

    public boolean allRequiredForSkinAnalysis() {
        return ConsentService.SKIN_ANALYSIS_REQUIRED.stream().allMatch(this::accepted);
    }
}
