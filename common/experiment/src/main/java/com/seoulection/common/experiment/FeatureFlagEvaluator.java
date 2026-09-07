package com.seoulection.common.experiment;

/** 실험 키와 사용자 식별자로 값을 조회하는 기술 계약. 개별 실험 정책은 포함하지 않는다. */
@FunctionalInterface
public interface FeatureFlagEvaluator extends AutoCloseable {
    FlagEvaluation evaluate(String distinctId, String flagKey);

    @Override
    default void close() {}

    static FeatureFlagEvaluator disabled() {
        return (distinctId, flagKey) -> FlagEvaluation.unavailable(FlagEvaluation.Status.DISABLED);
    }
}
