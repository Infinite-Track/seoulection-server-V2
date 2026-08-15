package com.seoulection.experiment;

import com.posthog.server.PostHog;
import com.posthog.server.PostHogConfig;
import com.posthog.server.PostHogInterface;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 분석 설정이 빠진 환경에서는 현재 QA 기본값인 비회원 허용(test)을 사용한다. */
@Configuration
public class ExperimentConfiguration {

    @Bean(destroyMethod = "close")
    GuestRecommendationExperiment guestRecommendationExperiment(
            @Value("${analytics.posthog.enabled:false}") boolean enabled,
            @Value("${analytics.posthog.project-token:}") String projectToken,
            @Value("${analytics.posthog.host:https://us.i.posthog.com}") String host,
            @Value("${experiment.guest-recommendation.flag-key:guest-recommendation-access}") String flagKey
    ) {
        if (!enabled || projectToken.isBlank()) {
            return distinctId -> GuestRecommendationExperiment.Assignment.test();
        }

        PostHogConfig config = PostHogConfig.builder(projectToken)
                .host(host)
                .build();
        PostHogInterface postHog = PostHog.with(config);
        return new PostHogGuestRecommendationExperiment(postHog, flagKey);
    }
}
