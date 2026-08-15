package com.seoulection.experiment;

import com.posthog.server.PostHogInterface;
import com.posthog.server.PostHogEvaluateFlagsOptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;

class GuestRecommendationExperimentFallbackTest {

    @Test
    @DisplayName("PostHog가 비활성이거나 설정이 없으면 test로 처리한다")
    void missingConfigurationFallsBackToTest() {
        GuestRecommendationExperiment experiment = new ExperimentConfiguration()
                .guestRecommendationExperiment(false, "", "https://us.i.posthog.com", "guest-recommendation-access");

        assertThat(experiment.evaluate(null).variant())
                .isEqualTo(GuestRecommendationExperiment.Variant.TEST);
    }

    @Test
    @DisplayName("PostHog distinct ID가 없으면 test로 처리한다")
    void missingDistinctIdFallsBackToTest() {
        PostHogInterface postHog = mock(PostHogInterface.class);
        GuestRecommendationExperiment experiment = new PostHogGuestRecommendationExperiment(
                postHog,
                "guest-recommendation-access"
        );

        assertThat(experiment.evaluate(null).variant())
                .isEqualTo(GuestRecommendationExperiment.Variant.TEST);
        verifyNoInteractions(postHog);
    }

    @Test
    @DisplayName("PostHog 평가 중 장애가 나면 test로 처리한다")
    void evaluationFailureFallsBackToTest() {
        PostHogInterface postHog = mock(PostHogInterface.class);
        given(postHog.evaluateFlags(eq("anon-id"), any(PostHogEvaluateFlagsOptions.class)))
                .willThrow(new IllegalStateException("PostHog unavailable"));
        GuestRecommendationExperiment experiment = new PostHogGuestRecommendationExperiment(
                postHog,
                "guest-recommendation-access"
        );

        assertThat(experiment.evaluate("anon-id").variant())
                .isEqualTo(GuestRecommendationExperiment.Variant.TEST);
    }
}
