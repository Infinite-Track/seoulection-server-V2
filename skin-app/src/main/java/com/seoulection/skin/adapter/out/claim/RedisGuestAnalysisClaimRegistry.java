package com.seoulection.skin.adapter.out.claim;

import com.seoulection.skin.application.port.out.GuestAnalysisClaimRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * {@link GuestAnalysisClaimRegistry} 의 Redis 구현 — {@code SET NX EX} 한 번으로 "처음인지" 판정과 기록을 원자적으로 한다.
 * 키({@code guest-claim:used:{analysisId}})는 티켓 만료까지만 산다. Redis 가 답하지 않으면 예외(fail-closed).
 */
@Component
@RequiredArgsConstructor
public class RedisGuestAnalysisClaimRegistry implements GuestAnalysisClaimRegistry {

    static final String KEY_PREFIX = "guest-claim:used:";
    private static final Duration MIN_TTL = Duration.ofSeconds(1);

    private final StringRedisTemplate redis;

    @Override
    public boolean markUsed(String analysisId, Instant expiresAt) {
        Duration ttl = Duration.between(Instant.now(), expiresAt);
        if (ttl.compareTo(MIN_TTL) < 0) {
            ttl = MIN_TTL; // 만료 직전 티켓도 기록은 남긴다 — TTL 0 은 Redis 가 거절한다
        }
        Boolean first = redis.opsForValue().setIfAbsent(KEY_PREFIX + analysisId, "1", ttl);
        if (first == null) {
            throw new IllegalStateException("비회원 분석 저장 티켓 사용 여부를 판정하지 못했다: " + analysisId);
        }
        return first;
    }
}
