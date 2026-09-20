package com.seoulection.identity.legal.application.dto;

import com.seoulection.identity.legal.domain.model.ConsentPolicy;
import com.seoulection.identity.legal.domain.model.ConsentType;

import java.util.Map;

public record ConsentStatus(Map<ConsentType, Boolean> accepted) {

    public boolean accepted(ConsentType type) {
        return Boolean.TRUE.equals(accepted.get(type));
    }

    public boolean allRequiredForSkinAnalysis() {
        return ConsentPolicy.SKIN_ANALYSIS_REQUIRED.stream().allMatch(this::accepted);
    }
}
