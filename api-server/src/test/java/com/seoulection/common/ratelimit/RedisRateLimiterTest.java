package com.seoulection.common.ratelimit;

import com.seoulection.TestcontainersConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 횟수 제한 카운터 자체를 검증한다.
 *
 * <p><b>동시성 테스트가 이 클래스의 존재 이유다.</b> 순차 호출만 검증하면 "읽고 나서 올리는" 구현도
 * 통과한다 — 이 저장소는 정확히 그 함정에 한 번 당했다(likely-mistakes #14c: 리프레시 회전을
 * {@code GET} 후 {@code DEL}로 짰더니 동시 10건이 <b>전부</b> 통과했고, 단일 요청 테스트로는 못 잡았다).
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class RedisRateLimiterTest {

    @Autowired
    RateLimiter rateLimiter;

    @Test
    @DisplayName("한도까지는 허용하고 그 다음부터 막는다")
    void allowsUpToLimitThenBlocks() {
        String key = uniqueKey();

        assertThat(rateLimiter.tryConsume(key, 2, Duration.ofMinutes(10)).allowed()).isTrue();
        assertThat(rateLimiter.tryConsume(key, 2, Duration.ofMinutes(10)).allowed()).isTrue();
        assertThat(rateLimiter.tryConsume(key, 2, Duration.ofMinutes(10)).allowed()).isFalse();
    }

    @Test
    @DisplayName("★ 동시에 들이쳐도 정확히 한도만 통과한다 — 순차 테스트로는 안 잡히는 race")
    void concurrentCalls_letExactlyLimitThrough() throws Exception {
        String key = uniqueKey();
        int limit = 2;
        int threads = 20;

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch startGun = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicInteger allowed = new AtomicInteger();

        for (int i = 0; i < threads; i++) {
            pool.submit(() -> {
                try {
                    startGun.await(); // 다 같이 출발해야 실제로 겹친다
                    if (rateLimiter.tryConsume(key, limit, Duration.ofMinutes(10)).allowed()) {
                        allowed.incrementAndGet();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }
        startGun.countDown();
        assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
        pool.shutdownNow();

        // "읽고 나서 올리는" 구현이면 여기서 20에 가까운 수가 나온다.
        assertThat(allowed.get()).isEqualTo(limit);
    }

    @Test
    @DisplayName("★ 창은 첫 호출부터 시작하고, 두드려도 연장되지 않는다")
    void windowStartsAtFirstCall_andIsNotExtendedByLaterCalls() throws Exception {
        String key = uniqueKey();
        Duration window = Duration.ofSeconds(30);

        Duration afterFirst = rateLimiter.tryConsume(key, 1, window).retryAfter();
        Thread.sleep(1_100); // 창이 실제로 줄어드는지 보려면 시간이 흘러야 한다
        Duration afterBlocked = rateLimiter.tryConsume(key, 1, window).retryAfter();

        // 매번 EXPIRE를 걸면 남은 시간이 30초로 되돌아간다 = 차단이 영원히 안 풀린다.
        assertThat(afterBlocked).isLessThan(afterFirst);
    }

    @Test
    @DisplayName("창이 지나면 다시 허용된다 — 만료가 실제로 걸려 있다는 증거")
    void allowsAgainAfterWindowExpires() throws Exception {
        String key = uniqueKey();
        Duration window = Duration.ofSeconds(1);

        assertThat(rateLimiter.tryConsume(key, 1, window).allowed()).isTrue();
        assertThat(rateLimiter.tryConsume(key, 1, window).allowed()).isFalse();

        Thread.sleep(1_500);

        // TTL이 안 걸렸다면(INCR 후 EXPIRE 사이에 죽은 경우) 여기서 영원히 false다.
        assertThat(rateLimiter.tryConsume(key, 1, window).allowed()).isTrue();
    }

    @Test
    @DisplayName("키가 다르면 서로 간섭하지 않는다")
    void keysAreIsolated() {
        String a = uniqueKey();
        String b = uniqueKey();

        assertThat(rateLimiter.tryConsume(a, 1, Duration.ofMinutes(10)).allowed()).isTrue();
        assertThat(rateLimiter.tryConsume(a, 1, Duration.ofMinutes(10)).allowed()).isFalse();
        assertThat(rateLimiter.tryConsume(b, 1, Duration.ofMinutes(10)).allowed()).isTrue();
    }

    /** 테스트끼리 같은 Redis를 공유하므로 키가 겹치면 서로를 오염시킨다. */
    private String uniqueKey() {
        return "test:ratelimit:" + UUID.randomUUID();
    }
}
