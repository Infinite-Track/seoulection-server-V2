package com.seoulection.identity.auth.adapter.out.persistence.redis;

import com.seoulection.configuration.security.AccessTokenBlacklist;

import com.seoulection.identity.TestcontainersConfiguration;
import com.seoulection.configuration.security.AccessTokenBlacklist;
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
        // 상한은 30분 + 시계 오차 여유분(60초). 그 이상이면 기록이 토큰보다 오래 사는 것이다.
        assertThat(ttlSeconds)
                .as("무효화 기록은 원 토큰의 만료 시각(+시계 오차 여유)까지만 유지되어야 한다")
                .isNotNull()
                .isGreaterThan(0)
                .isLessThanOrEqualTo(Duration.ofMinutes(31).toSeconds());
    }

    @Test
    @DisplayName("★ TTL에는 시계 오차 여유(60초)가 붙는다 — exp에 딱 끊으면 만료 직후 토큰이 되살아난다")
    void revoked_ttlCoversClockSkew() {
        String jti = "jti-skew-" + System.nanoTime();
        blacklist.revoke(jti, Instant.now().plus(Duration.ofMinutes(30)));

        Long ttlSeconds = redis.getExpire("blacklist:" + jti, TimeUnit.SECONDS);

        // NimbusJwtDecoder는 exp가 지나도 60초는 유효로 판정한다. 기록이 exp에 사라지면 그 60초 동안
        // "디코더는 통과 + 블랙리스트엔 없음" → 로그아웃한 토큰이 다시 통한다.
        assertThat(ttlSeconds)
                .as("기록은 원 토큰의 만료 시각보다 오래(오차 허용치만큼 더) 살아야 한다")
                .isGreaterThan(Duration.ofMinutes(30).toSeconds());
    }

    @Test
    @DisplayName("★ 만료 직후(오차 허용치 안) 토큰도 기록된다 — 아직 검증을 통과하는 토큰이다")
    void justExpiredWithinSkew_isStored() {
        String jti = "jti-just-expired-" + System.nanoTime();

        // exp가 30초 전 = 디코더가 아직 받아주는 구간. 여기서 기록을 건너뛰면 그 토큰은 30초를 더 통한다.
        blacklist.revoke(jti, Instant.now().minus(Duration.ofSeconds(30)));

        assertThat(blacklist.isRevoked(jti)).isTrue();
    }

    @Test
    @DisplayName("오차 허용치까지 지난 토큰은 기록하지 않는다 (검증에서 어차피 걸린다)")
    void longExpired_notStored() {
        String jti = "jti-past-" + System.nanoTime();

        // 5분 전 만료 — 시계 오차를 감안해도 디코더가 거부한다. 기록할 이유가 없다.
        blacklist.revoke(jti, Instant.now().minus(Duration.ofMinutes(5)));

        assertThat(blacklist.isRevoked(jti)).isFalse();
    }
}
