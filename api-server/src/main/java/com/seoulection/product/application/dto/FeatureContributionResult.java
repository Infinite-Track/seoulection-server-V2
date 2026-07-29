package com.seoulection.product.application.dto;

import java.util.List;

public record FeatureContributionResult(
        String feature,
        double contribution,
        List<String> targets
) {
    public FeatureContributionResult {
        targets = targets == null ? List.of() : List.copyOf(targets);
    }
}
