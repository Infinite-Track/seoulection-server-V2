package com.seoulection.experiment;

import com.posthog.server.PostHogEvaluateFlagsOptions;
import com.posthog.server.PostHogFeatureFlagEvaluations;
import com.posthog.server.PostHogInterface;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/** PostHog multivariate flag의 control/test 값을 서버에서 평가한다. */
final class PostHogGuestRecommendationExperiment implements GuestRecommendationExperiment {

    private static final Logger log = LoggerFactory.getLogger(PostHogGuestRecommendationExperiment.class);

    private final PostHogInterface postHog;
    private final String flagKey;

    PostHogGuestRecommendationExperiment(PostHogInterface postHog, String flagKey) {
        this.postHog = postHog;
        this.flagKey = flagKey;
    }

    @Override
    public Assignment evaluate(String distinctId) {
        if (distinctId == null || distinctId.isBlank()) {
            return Assignment.test();
        }

        try {
            PostHogFeatureFlagEvaluations flags = postHog.evaluateFlags(
                    distinctId,
                    PostHogEvaluateFlagsOptions.builder()
                            .flagKeys(List.of(flagKey))
                            .build()
            );
            Object value = flags.getFlag(flagKey);
            // 명시적인 control/false만 회원 전용으로 막는다. 플래그 누락(null)이나 예상 밖 값은
            // 현재 QA 기본값인 test로 처리해 프론트와 결과를 일치시킨다.
            return new Assignment(
                    "control".equals(value) || Boolean.FALSE.equals(value)
                            ? Variant.CONTROL
                            : Variant.TEST
            );
        } catch (RuntimeException e) {
            log.warn("PostHog 비회원 추천 실험 평가 실패. test로 처리한다. flagKey={}", flagKey, e);
            return Assignment.test();
        }
    }

    @Override
    public void close() {
        postHog.close();
    }
}
