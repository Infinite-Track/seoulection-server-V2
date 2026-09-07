package com.seoulection.experiment;

import com.seoulection.common.experiment.FeatureFlagEvaluator;
import com.seoulection.common.experiment.FlagEvaluation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import static org.assertj.core.api.Assertions.assertThat;

class GuestRecommendationExperimentFallbackTest {
    @ParameterizedTest
    @EnumSource(value = FlagEvaluation.Status.class, names = "SUCCESS", mode = EnumSource.Mode.EXCLUDE)
    void unavailableEvaluationsPreserveGuestAccess(FlagEvaluation.Status status) {
        var experiment = new FlagBasedGuestRecommendationExperiment(
                (id, key) -> FlagEvaluation.unavailable(status), "guest-recommendation-access");
        assertThat(experiment.evaluate("anon-id").allowsGuestRecommendation()).isTrue();
    }

    @Test
    void onlyExplicitControlOrFalseBlocksGuestAccess() {
        for (Object value : new Object[]{"control", false, "test", true, "unexpected"}) {
            var experiment = new FlagBasedGuestRecommendationExperiment((id, key) -> {
                assertThat(id).isEqualTo("anon-id");
                assertThat(key).isEqualTo("custom-guest-flag");
                return FlagEvaluation.resolved(value);
            }, "custom-guest-flag");
            assertThat(experiment.evaluate("anon-id").allowsGuestRecommendation())
                    .isEqualTo(!"control".equals(value) && !Boolean.FALSE.equals(value));
        }
    }

    @Test
    void disabledConfigurationNeedsNoClient() {
        var configuration = new ExperimentConfiguration();
        try (FeatureFlagEvaluator evaluator = configuration.featureFlagEvaluator(false, "", "unused")) {
            var experiment = configuration.guestRecommendationExperiment(evaluator, "guest-recommendation-access");
            assertThat(experiment.evaluate(null).allowsGuestRecommendation()).isTrue();
        }
    }
}
