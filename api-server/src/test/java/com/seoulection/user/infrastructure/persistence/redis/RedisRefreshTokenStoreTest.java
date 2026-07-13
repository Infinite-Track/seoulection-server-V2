package com.seoulection.user.infrastructure.persistence.redis;

import com.seoulection.TestcontainersConfiguration;
import com.seoulection.user.application.RefreshTokenStore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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

    @Test
    @DisplayName("저장한 토큰은 한 번 소비되고, 두 번째 소비는 빈 값이다 (회전)")
    void consume_onlyOnce() {
        String token = "token-" + System.nanoTime();
        store.save(token, 7L, Duration.ofMinutes(5));

        assertThat(store.consume(token)).contains(7L);
        // 한 번 쓴 리프레시 토큰은 죽는다(FR-012).
        assertThat(store.consume(token)).isEmpty();
    }

    @Test
    @DisplayName("저장되지 않은 토큰은 소비되지 않는다")
    void consume_unknownToken() {
        assertThat(store.consume("never-saved")).isEmpty();
    }

    @Test
    @DisplayName("★ 같은 토큰으로 10개가 동시에 갱신을 시도하면 정확히 1개만 성공한다 (FR-013/SC-007)")
    void consume_isAtomicUnderConcurrency() throws Exception {
        String token = "concurrent-" + System.nanoTime();
        store.save(token, 7L, Duration.ofMinutes(5));

        int attempts = 10;
        ExecutorService pool = Executors.newFixedThreadPool(attempts);
        try {
            List<Callable<Optional<Long>>> tasks = IntStream.range(0, attempts)
                    .<Callable<Optional<Long>>>mapToObj(i -> () -> store.consume(token))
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
