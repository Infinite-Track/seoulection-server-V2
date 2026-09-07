package com.seoulection.experiment;

import com.seoulection.common.experiment.FeatureFlagEvaluator;
import com.seoulection.common.experiment.FlagEvaluation;

/** 비회원 추천 정책: 명시적 control/false만 차단하고 평가 불가 시 기존 QA 정책(test)을 유지한다. */
final class FlagBasedGuestRecommendationExperiment implements GuestRecommendationExperiment {
    private final FeatureFlagEvaluator evaluator;
    private final String flagKey;

    FlagBasedGuestRecommendationExperiment(FeatureFlagEvaluator evaluator, String flagKey) {
        this.evaluator = evaluator;
        this.flagKey = flagKey;
    }

    @Override
    public Assignment evaluate(String distinctId) {
        FlagEvaluation result = evaluator.evaluate(distinctId, flagKey);
        if (result.status() != FlagEvaluation.Status.SUCCESS) {
            return Assignment.test();
        }
        return "control".equals(result.value()) || Boolean.FALSE.equals(result.value())
                ? Assignment.control() : Assignment.test();
    }
}
