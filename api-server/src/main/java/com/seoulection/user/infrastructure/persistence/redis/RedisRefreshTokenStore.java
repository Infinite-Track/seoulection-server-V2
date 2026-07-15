package com.seoulection.user.infrastructure.persistence.redis;

import com.seoulection.user.application.RefreshTokenStore;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.Optional;

/**
 * 리프레시 토큰을 Redis에 보관한다. 키 {@code refresh:{token}} → 값 {@code userId}, TTL 2주.
 *
 * <p>TTL을 저장소에 맡기므로 만료된 토큰을 지우는 배치·스케줄러가 필요 없다.
 */
@Repository
@RequiredArgsConstructor
public class RedisRefreshTokenStore implements RefreshTokenStore {

    private static final String KEY_PREFIX = "refresh:";

    private final StringRedisTemplate redis;

    @Override
    public void save(String token, Long userId, Duration ttl) {
        redis.opsForValue().set(key(token), String.valueOf(userId), ttl);
    }

    /**
     * {@inheritDoc}
     *
     * <p><b>⚠️ {@code get()} 후 {@code delete()}로 구현하면 안 된다.</b> 두 연산 사이에 다른 요청이
     * 끼어들어 <b>둘 다 조회에 성공</b>하고, 결과적으로 같은 리프레시 토큰으로 여러 번 갱신할 수 있게 된다.
     * (실측: 동시 10건 → 10건 전부 성공. 단일 요청 테스트로는 절대 드러나지 않는다.)
     *
     * <p>{@code getAndDelete}는 Redis의 {@code GETDEL} — <b>조회와 삭제가 하나의 원자적 명령</b>이라
     * 동시 요청 중 정확히 하나만 값을 받는다(FR-013).
     */
    @Override
    public Optional<Long> consume(String token) {
        String userId = redis.opsForValue().getAndDelete(key(token));
        return Optional.ofNullable(userId).map(Long::valueOf);
    }

    private String key(String token) {
        return KEY_PREFIX + token;
    }
}
