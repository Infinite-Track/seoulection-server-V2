package com.seoulection.skin.adapter.out.claim;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RedisGuestAnalysisClaimRegistryTest {

    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> ops = mock(ValueOperations.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final RedisGuestAnalysisClaimRegistry registry = new RedisGuestAnalysisClaimRegistry(redis);

    @Test
    @DisplayName("SET NX 결과로 처음인지 판정하고, 만료가 지난 티켓도 최소 1초는 기록한다")
    void setIfAbsentDecides() {
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.setIfAbsent(eq("guest-claim:used:a-1"), eq("1"), any(Duration.class))).thenReturn(true, false);

        assertThat(registry.markUsed("a-1", Instant.now().minusSeconds(5))).isTrue();
        assertThat(registry.markUsed("a-1", Instant.now().plusSeconds(60))).isFalse();
        verify(ops).setIfAbsent("guest-claim:used:a-1", "1", Duration.ofSeconds(1));
    }

    @Test
    @DisplayName("Redis 가 판정하지 못하면(null) 예외 — 장애 중 중복 저장을 열지 않는다")
    void nullIsFailure() {
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.setIfAbsent(any(), any(), any(Duration.class))).thenReturn(null);

        assertThatThrownBy(() -> registry.markUsed("a-1", Instant.now().plusSeconds(60)))
                .isInstanceOf(IllegalStateException.class);
    }
}
