package com.seoulection.experiment;

import com.seoulection.common.experiment.FeatureFlagEvaluator;
import com.seoulection.common.experiment.PostHogFeatureFlagEvaluator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 실행 앱이 PostHog 활성화와 설정을 제공하고, 추천 실험 정책을 조립한다. */
@Configuration
public class ExperimentConfiguration {
    @Bean(destroyMethod = "close")
    FeatureFlagEvaluator featureFlagEvaluator(
            @Value("${analytics.posthog.enabled:false}") boolean enabled,
            @Value("${analytics.posthog.project-token:}") String projectToken,
            @Value("${analytics.posthog.host:https://us.i.posthog.com}") String host) {
        return PostHogFeatureFlagEvaluator.create(enabled, projectToken, host);
    }

    @Bean
    GuestRecommendationExperiment guestRecommendationExperiment(
            FeatureFlagEvaluator evaluator,
            @Value("${experiment.guest-recommendation.flag-key:guest-recommendation-access}") String flagKey) {
        return new FlagBasedGuestRecommendationExperiment(evaluator, flagKey);
    }
}
