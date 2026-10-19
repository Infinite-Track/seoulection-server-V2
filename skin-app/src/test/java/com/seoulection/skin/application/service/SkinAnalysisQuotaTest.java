package com.seoulection.skin.application.service;

import com.seoulection.common.ratelimit.RateLimitExceededException;
import com.seoulection.common.ratelimit.RateLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SkinAnalysisQuotaTest {

    private final RateLimiter rateLimiter = mock(RateLimiter.class);
    private SkinAnalysisQuota quota;

    @BeforeEach
    void setUp() {
        quota = new SkinAnalysisQuota(rateLimiter);
        ReflectionTestUtils.setField(quota, "analyzeLimit", 2);
        ReflectionTestUtils.setField(quota, "analyzeWindow", Duration.ofDays(7));
    }

    @Test
    @DisplayName("사용자 키로 세고, 되돌림도 같은 키다 — 키가 어긋나면 되돌림이 허공에 간다")
    void consumeAndRefundShareTheUserKey() {
        when(rateLimiter.tryConsume(anyString(), anyInt(), any()))
                .thenReturn(new RateLimiter.Decision(true, Duration.ZERO));

        quota.consume(7L);
        quota.refund(7L, "NO_FACE");

        verify(rateLimiter).tryConsume(eq("analyze:user:7"), eq(2), eq(Duration.ofDays(7)));
        verify(rateLimiter).refund("analyze:user:7");
    }

    @Test
    @DisplayName("한도를 넘기면 429 예외")
    void exceededLimitThrows() {
        when(rateLimiter.tryConsume(anyString(), anyInt(), any()))
                .thenReturn(new RateLimiter.Decision(false, Duration.ofHours(3)));

        assertThatThrownBy(() -> quota.consume(7L)).isInstanceOf(RateLimitExceededException.class);
    }

    @Test
    @DisplayName("되돌림이 실패해도(Redis 장애) 예외를 올리지 않는다 — 원래 안내를 가리지 않게")
    void refundFailureIsSwallowed() {
        doThrow(new IllegalStateException("redis down")).when(rateLimiter).refund(anyString());

        assertThatCode(() -> quota.refund(7L, "NO_FACE")).doesNotThrowAnyException();
    }
}
