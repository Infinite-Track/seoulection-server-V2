package com.seoulection.user.infrastructure.persistence.redis;

import com.seoulection.TestcontainersConfiguration;
import com.seoulection.user.application.AccessTokenBlacklist;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class RedisAccessTokenBlacklistTest {

    @Autowired
    AccessTokenBlacklist blacklist;

    @Autowired
    StringRedisTemplate redis;

    @Test
    @DisplayName("무효화한 토큰은 취소된 것으로 조회된다")
    void revoked_isRevoked() {
        String jti = "jti-" + System.nanoTime();
        assertThat(blacklist.isRevoked(jti)).isFalse();

        blacklist.revoke(jti, Instant.now().plus(Duration.ofMinutes(30)));

        assertThat(blacklist.isRevoked(jti)).isTrue();
    }

    @Test
    @DisplayName("★ 무효화 기록에는 TTL이 걸린다 — 없으면 로그아웃할 때마다 Redis가 무한히 커진다 (SC-008)")
    void revoked_hasExpiry() {
        String jti = "jti-ttl-" + System.nanoTime();
        blacklist.revoke(jti, Instant.now().plus(Duration.ofMinutes(30)));

        Long ttlSeconds = redis.getExpire("blacklist:" + jti, TimeUnit.SECONDS);

        // -1이면 "TTL 없음"(영구) — 어차피 30분 뒤 만료로 죽을 토큰의 기록을 영원히 들고 있게 된다.
        assertThat(ttlSeconds)
                .as("무효화 기록은 원 토큰의 만료 시각까지만 유지되어야 한다")
                .isNotNull()
                .isGreaterThan(0)
                .isLessThanOrEqualTo(Duration.ofMinutes(30).toSeconds());
    }

    @Test
    @DisplayName("이미 만료된 토큰은 기록하지 않는다 (검증에서 어차피 걸린다)")
    void alreadyExpired_notStored() {
        String jti = "jti-past-" + System.nanoTime();

        blacklist.revoke(jti, Instant.now().minus(Duration.ofMinutes(1)));

        assertThat(blacklist.isRevoked(jti)).isFalse();
    }
}
