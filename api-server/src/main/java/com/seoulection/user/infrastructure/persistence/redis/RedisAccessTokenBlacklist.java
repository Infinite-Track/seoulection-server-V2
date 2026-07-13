package com.seoulection.user.infrastructure.persistence.redis;

import com.seoulection.user.application.AccessTokenBlacklist;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.time.Instant;

/**
 * 무효화된 액세스 토큰을 Redis에 기록한다. 키 {@code blacklist:{jti}} — <b>존재 자체가 "죽었다"는 의미</b>라
 * 값은 쓰지 않는다(자리표시자 {@code "1"}).
 *
 * <p><b>TTL이 이 설계의 핵심이다.</b> 기록을 원 토큰의 만료 시각까지만 유지하면, 로그아웃이 아무리 누적돼도
 * 저장소에 남는 건 <b>최대 30분치</b>뿐이다. TTL을 안 걸면 로그아웃할 때마다 키가 영구히 쌓인다.
 */
@Repository
@RequiredArgsConstructor
public class RedisAccessTokenBlacklist implements AccessTokenBlacklist {

    private static final String KEY_PREFIX = "blacklist:";
    private static final String PRESENT = "1";

    private final StringRedisTemplate redis;

    @Override
    public void revoke(String tokenId, Instant expiresAt) {
        Duration remaining = Duration.between(Instant.now(), expiresAt);
        if (remaining.isNegative() || remaining.isZero()) {
            return; // 이미 만료된 토큰 — 어차피 검증에서 걸린다. 기록할 이유가 없다.
        }
        redis.opsForValue().set(key(tokenId), PRESENT, remaining);
    }

    @Override
    public boolean isRevoked(String tokenId) {
        return redis.hasKey(key(tokenId));
    }

    private String key(String tokenId) {
        return KEY_PREFIX + tokenId;
    }
}
