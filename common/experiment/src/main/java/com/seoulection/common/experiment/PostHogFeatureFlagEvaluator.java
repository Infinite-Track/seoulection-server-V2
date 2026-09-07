package com.seoulection.common.experiment;

import com.posthog.server.PostHog;
import com.posthog.server.PostHogConfig;
import com.posthog.server.PostHogEvaluateFlagsOptions;
import com.posthog.server.PostHogInterface;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** PostHog SDK와 클라이언트 수명 관리를 이 모듈 안에 가둔다. */
public final class PostHogFeatureFlagEvaluator implements FeatureFlagEvaluator {
    private static final Logger log = LoggerFactory.getLogger(PostHogFeatureFlagEvaluator.class);
    private final PostHogInterface client;

    PostHogFeatureFlagEvaluator(PostHogInterface client) {
        this.client = client;
    }

    public static FeatureFlagEvaluator create(boolean enabled, String projectToken, String host) {
        if (!enabled || projectToken == null || projectToken.isBlank()) {
            return FeatureFlagEvaluator.disabled();
        }
        return new PostHogFeatureFlagEvaluator(PostHog.with(
                PostHogConfig.builder(projectToken).host(host).build()));
    }

    @Override
    public FlagEvaluation evaluate(String distinctId, String flagKey) {
        if (distinctId == null || distinctId.isBlank() || flagKey == null || flagKey.isBlank()) {
            return FlagEvaluation.unavailable(FlagEvaluation.Status.INVALID_INPUT);
        }
        try {
            var flags = client.evaluateFlags(distinctId,
                    PostHogEvaluateFlagsOptions.builder().flagKeys(List.of(flagKey)).build());
            return FlagEvaluation.resolved(flags.getFlag(flagKey));
        } catch (RuntimeException e) {
            log.warn("PostHog flag evaluation failed. flagKey={}", flagKey);
            return FlagEvaluation.unavailable(FlagEvaluation.Status.FAILED);
        }
    }

    @Override
    public void close() {
        client.close();
    }
}
