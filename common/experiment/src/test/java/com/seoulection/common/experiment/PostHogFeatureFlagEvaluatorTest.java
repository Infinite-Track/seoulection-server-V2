package com.seoulection.common.experiment;

import com.posthog.server.PostHogInterface;
import com.posthog.server.PostHogFeatureFlagEvaluations;
import com.posthog.server.PostHogEvaluateFlagsOptions;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class PostHogFeatureFlagEvaluatorTest {
    private final PostHogInterface client = mock(PostHogInterface.class);
    private final PostHogFeatureFlagEvaluator evaluator = new PostHogFeatureFlagEvaluator(client);

    @Test
    void preservesFalseAndVariantsWithoutInterpretingPolicy() {
        var flags = mock(PostHogFeatureFlagEvaluations.class);
        when(client.evaluateFlags(eq("anon"), any(PostHogEvaluateFlagsOptions.class))).thenReturn(flags);
        for (Object value : new Object[]{false, true, "control", "test", "another-variant"}) {
            when(flags.getFlag("flag")).thenReturn(value);
            assertThat(evaluator.evaluate("anon", "flag"))
                    .isEqualTo(new FlagEvaluation(FlagEvaluation.Status.SUCCESS, value));
        }
    }

    @Test
    void missingFlagIsDifferentFromFalse() {
        var flags = mock(PostHogFeatureFlagEvaluations.class);
        when(client.evaluateFlags(eq("anon"), any(PostHogEvaluateFlagsOptions.class))).thenReturn(flags);
        assertThat(evaluator.evaluate("anon", "missing").status()).isEqualTo(FlagEvaluation.Status.MISSING);
    }

    @Test
    void sdkFailureDoesNotChooseAVariant() {
        when(client.evaluateFlags(eq("anon"), any(PostHogEvaluateFlagsOptions.class)))
                .thenThrow(new IllegalStateException("unavailable"));
        assertThat(evaluator.evaluate("anon", "flag"))
                .isEqualTo(FlagEvaluation.unavailable(FlagEvaluation.Status.FAILED));
    }

    @Test
    void invalidInputNeverContactsPostHog() {
        assertThat(evaluator.evaluate(null, "flag").status()).isEqualTo(FlagEvaluation.Status.INVALID_INPUT);
        assertThat(evaluator.evaluate(" ", "flag").status()).isEqualTo(FlagEvaluation.Status.INVALID_INPUT);
        assertThat(evaluator.evaluate("anon", "").status()).isEqualTo(FlagEvaluation.Status.INVALID_INPUT);
        verifyNoInteractions(client);
    }

    @Test
    void disabledOrMissingTokenRequiresNoNetwork() {
        try (var disabled = PostHogFeatureFlagEvaluator.create(false, "token", "unused");
             var missing = PostHogFeatureFlagEvaluator.create(true, "", "unused")) {
            assertThat(disabled.evaluate("anon", "flag").status()).isEqualTo(FlagEvaluation.Status.DISABLED);
            assertThat(missing.evaluate("anon", "flag").status()).isEqualTo(FlagEvaluation.Status.DISABLED);
        }
    }

    @Test
    void closesOwnedClient() {
        evaluator.close();
        verify(client).close();
    }
}
