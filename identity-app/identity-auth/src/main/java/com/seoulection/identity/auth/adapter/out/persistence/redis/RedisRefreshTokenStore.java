package com.seoulection.identity.auth.adapter.out.persistence.redis;

import com.seoulection.identity.auth.application.port.out.RefreshTokenStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.Optional;

/**
 * 리프레시 토큰을 Redis에 보관한다. 키 {@code refresh:{token}} → 값 {@code {userId}:{generation}}, TTL 2주.
 *
 * <p>TTL을 저장소에 맡기므로 만료된 토큰을 지우는 배치·스케줄러가 필요 없다.
 *
 * <p><b>값에 세대를 함께 적는 이유:</b> 리프레시 토큰은 불투명 랜덤 문자열이라 토큰 자체에 아무 정보가 없다.
 * 비밀번호 변경으로 올라간 세대와 비교하려면 여기 적어두는 수밖에 없다.
 * (자세한 이유는 {@link RefreshTokenStore#save} 참고.)
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class RedisRefreshTokenStore implements RefreshTokenStore {

    private static final String KEY_PREFIX = "refresh:";
    private static final String SEPARATOR = ":";

    private final StringRedisTemplate redis;

    @Override
    public void save(String token, Long userId, long generation, Duration ttl) {
        redis.opsForValue().set(key(token), userId + SEPARATOR + generation, ttl);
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
    public Optional<StoredRefreshToken> consume(String token) {
        return Optional.ofNullable(redis.opsForValue().getAndDelete(key(token)))
                .flatMap(RedisRefreshTokenStore::parse);
    }

    /**
     * 값이 깨져 있으면 <b>예외를 던지지 않고 없는 것으로 친다.</b> 여기서 터뜨리면 500이 나가는데,
     * 클라이언트가 할 수 있는 일은 어차피 재로그인뿐이라 401이 정직한 응답이다.
     * (이미 GETDEL로 지워졌으므로 그 값이 재사용되지도 않는다.)
     */
    private static Optional<StoredRefreshToken> parse(String value) {
        int separator = value.lastIndexOf(SEPARATOR);
        if (separator < 0) {
            log.warn("리프레시 토큰 값의 형식이 올바르지 않다(구분자 없음) — 없는 것으로 처리한다");
            return Optional.empty();
        }
        try {
            return Optional.of(new StoredRefreshToken(
                    Long.parseLong(value.substring(0, separator)),
                    Long.parseLong(value.substring(separator + 1))));
        } catch (NumberFormatException e) {
            log.warn("리프레시 토큰 값을 숫자로 읽을 수 없다 — 없는 것으로 처리한다");
            return Optional.empty();
        }
    }

    private String key(String token) {
        return KEY_PREFIX + token;
    }
}
