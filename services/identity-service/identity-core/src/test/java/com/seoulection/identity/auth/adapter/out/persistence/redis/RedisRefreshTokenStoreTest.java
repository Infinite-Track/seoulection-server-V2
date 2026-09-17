package com.seoulection.identity.auth.adapter.out.persistence.redis;

import com.seoulection.identity.TestcontainersConfiguration;
import com.seoulection.identity.auth.application.port.out.RefreshTokenStore;
import com.seoulection.identity.auth.application.port.out.RefreshTokenStore.StoredRefreshToken;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 리프레시 토큰 저장소 — Testcontainers Redis 실물에 대고 검증한다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class RedisRefreshTokenStoreTest {

    @Autowired
    RefreshTokenStore store;

    @Autowired
    StringRedisTemplate redis;

    @Test
    @DisplayName("저장한 토큰은 한 번 소비되고, 두 번째 소비는 빈 값이다 (회전)")
    void consume_onlyOnce() {
        String token = "token-" + System.nanoTime();
        store.save(token, 7L, 0L, Duration.ofMinutes(5));

        assertThat(store.consume(token)).map(StoredRefreshToken::userId).contains(7L);
        // 한 번 쓴 리프레시 토큰은 죽는다(FR-012).
        assertThat(store.consume(token)).isEmpty();
    }

    @Test
    @DisplayName("★ 발급 당시의 세대가 함께 보관된다 — 이게 없으면 비밀번호 변경이 리프레시를 못 죽인다")
    void save_keepsGeneration() {
        String token = "gen-" + System.nanoTime();
        // 리프레시 토큰은 불투명 랜덤 문자열이라 토큰 자체에 아무 정보가 없다. 저장소가 기억하지 않으면
        // 현재 세대와 비교할 방법이 사라지고, 공격자가 옛 리프레시로 새 액세스 토큰을 받아 그대로 복귀한다.
        store.save(token, 7L, 3L, Duration.ofDays(14));

        assertThat(store.consume(token))
                .map(StoredRefreshToken::generation)
                .as("발급 당시 세대가 저장·복원되어야 한다")
                .contains(3L);
    }

    @Test
    @DisplayName("저장되지 않은 토큰은 소비되지 않는다")
    void consume_unknownToken() {
        assertThat(store.consume("never-saved")).isEmpty();
    }

    @Test
    @DisplayName("★ 저장 시 TTL이 걸린다 — 안 걸면 리프레시 토큰이 영원히 유효해진다")
    void save_setsExpiry() {
        String token = "ttl-" + System.nanoTime();
        store.save(token, 7L, 0L, Duration.ofDays(14));

        Long ttlSeconds = redis.getExpire("refresh:" + token, TimeUnit.SECONDS);

        // -1이면 "TTL 없음"(영구). 그러면 유출된 리프레시 토큰이 회수될 때까지 무한히 살아있다.
        assertThat(ttlSeconds)
                .as("리프레시 토큰은 2주 뒤 저장소가 스스로 지워야 한다(정리 배치 없이)")
                .isNotNull()
                .isGreaterThan(0)
                .isLessThanOrEqualTo(Duration.ofDays(14).toSeconds());
    }

    @Test
    @DisplayName("★ TTL이 지나 만료된 리프레시 토큰은 거부된다 (= 재로그인 필요)")
    void expiredToken_isRejected() throws InterruptedException {
        String token = "expiring-" + System.nanoTime();
        store.save(token, 7L, 0L, Duration.ofSeconds(1)); // 수명을 1초로 줄여 만료를 실제로 재현

        Thread.sleep(1_500); // Redis가 키를 지우기를 기다린다 (consume은 삭제를 동반하므로 미리 확인하지 않는다)

        // 키가 사라지면 '모르는 토큰'과 완전히 같아진다 — 만료·위조·이미 회전됨이 전부
        // 같은 빈 값이라 사유가 구별되지 않는다(SC-003). 사용자에겐 401 → 재로그인.
        assertThat(store.consume(token))
                .as("2주(테스트에선 1초)가 지난 리프레시 토큰은 갱신에 쓸 수 없다")
                .isEmpty();
    }

    @Test
    @DisplayName("★ 같은 토큰으로 10개가 동시에 갱신을 시도하면 정확히 1개만 성공한다 (FR-013/SC-007)")
    void consume_isAtomicUnderConcurrency() throws Exception {
        String token = "concurrent-" + System.nanoTime();
        store.save(token, 7L, 0L, Duration.ofMinutes(5));

        int attempts = 10;
        ExecutorService pool = Executors.newFixedThreadPool(attempts);
        try {
            List<Callable<Optional<StoredRefreshToken>>> tasks = IntStream.range(0, attempts)
                    .<Callable<Optional<StoredRefreshToken>>>mapToObj(i -> () -> store.consume(token))
                    .toList();

            long winners = pool.invokeAll(tasks).stream()
                    .map(RedisRefreshTokenStoreTest::get)
                    .filter(Optional::isPresent)
                    .count();

            // "조회 후 삭제"로 구현하면 여러 스레드가 조회를 나란히 통과해 둘 이상이 승자가 된다.
            // 그러면 유출된 리프레시 토큰으로 무한히 갱신할 수 있게 되므로 회전이 무의미해진다.
            assertThat(winners)
                    .as("동시 갱신 %d건 중 승자는 정확히 1명이어야 한다 (원자적 소비)", attempts)
                    .isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    private static <T> T get(Future<T> future) {
        try {
            return future.get();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
