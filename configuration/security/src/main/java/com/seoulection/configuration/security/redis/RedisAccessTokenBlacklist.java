package com.seoulection.configuration.security.redis;

import com.seoulection.configuration.security.AccessTokenBlacklist;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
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
// 🔴 토큰 모드에서만 만든다. 헤더 모드 서비스(skin·product·알림)는 JWT 라이브러리를 클래스패스에
//    두지 않으므로, 조건 없이 @Component 면 스캔 도중 NoClassDefFoundError 로 **기동이 죽는다**
//    (2026-09-02 실측: 알림 서비스에서 "org/springframework/security/oauth2/jwt/JwtDecoder").
@ConditionalOnProperty(name = "app.auth.mode", havingValue = "token", matchIfMissing = true)
@Repository
@RequiredArgsConstructor
public class RedisAccessTokenBlacklist implements AccessTokenBlacklist {

    private static final String KEY_PREFIX = "blacklist:";
    private static final String PRESENT = "1";

    /**
     * {@code NimbusJwtDecoder}의 기본 시계 오차 허용치. <b>디코더는 {@code exp}가 지난 토큰도 이만큼은 유효로 본다.</b>
     *
     * <p>기록을 {@code exp}에 정확히 끊으면, 그 사이(만료 직후 60초) 동안 <b>디코더는 통과시키는데 블랙리스트 키는
     * 이미 사라져</b> 로그아웃한 토큰이 되살아난다. 기록을 오차 허용치만큼 더 살려 그 창을 닫는다.
     * 대가는 Redis에 남는 양이 30분치에서 31분치가 되는 것뿐이다.
     */
    private static final Duration CLOCK_SKEW_MARGIN = Duration.ofSeconds(60);

    private final StringRedisTemplate redis;

    @Override
    public void revoke(String tokenId, Instant expiresAt) {
        // 여유분을 더한 뒤에 음수를 판정한다 — 만료 직후(오차 허용치 안) 토큰은 아직 검증을 통과하므로
        // "이미 만료됐으니 기록할 필요 없다"가 성립하지 않는다.
        Duration remaining = Duration.between(Instant.now(), expiresAt).plus(CLOCK_SKEW_MARGIN);
        if (remaining.isNegative() || remaining.isZero()) {
            return; // 오차 허용치까지 지난 토큰 — 어떤 경로로도 검증을 통과할 수 없다. 기록할 이유가 없다.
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
