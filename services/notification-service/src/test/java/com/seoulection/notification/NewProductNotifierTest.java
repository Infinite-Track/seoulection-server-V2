package com.seoulection.notification;

import com.seoulection.notification.application.NewProductNotifier;
import com.seoulection.notification.application.port.NewProductFeed;
import com.seoulection.notification.application.port.NotificationAudience;
import com.seoulection.notification.domain.entity.Notification;
import com.seoulection.notification.domain.entity.NotificationTargetType;
import com.seoulection.notification.domain.repository.NotificationRepository;
import com.seoulection.notification.domain.repository.ScanCheckpointRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;

/**
 * 신규 상품 알림의 핵심 동작.
 *
 * <p>상품·사용자는 다른 서비스 소유라 포트를 스텁한다 — 그게 실제 구조이기도 하다(FR-023a).
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class NewProductNotifierTest {

    private static final Long USER_A = 1001L;
    private static final Long USER_B = 1002L;

    @Autowired
    NewProductNotifier notifier;

    @Autowired
    NotificationRepository notifications;

    @Autowired
    ScanCheckpointRepository checkpoint;

    @Autowired
    JdbcTemplate jdbcTemplate;

    /**
     * ⚠️ 테스트가 같은 컨테이너·같은 DB 를 공유한다. 비우지 않으면 앞 테스트가 만든 알림이 남아
     * "빈 목록" 단언이 엉뚱하게 실패한다(2026-09-02 실측).
     * 🔴 {@code @Transactional} 롤백으로는 안 된다 — 동시성 테스트가 <b>실제 커밋</b>을 필요로 한다.
     */
    @BeforeEach
    void clearTables() {
        jdbcTemplate.execute("truncate table notification, device_registration, scan_checkpoint");
    }

    @MockitoBean
    NewProductFeed productFeed;

    @MockitoBean
    NotificationAudience audience;

    private NewProductFeed.NewProduct product(String name, Instant at) {
        return new NewProductFeed.NewProduct(1L, name, "브랜드", at);
    }

    @Test
    @DisplayName("★ 첫 실행은 알리지 않고 기준선만 세운다 — 기존 재고가 한꺼번에 나가면 안 된다")
    void firstRun_setsBaselineWithoutNotifying() {
        notifier.scanAndNotify();

        assertThat(checkpoint.lastScannedAt()).isPresent();
        assertThat(notifications.findByUser(USER_A, 10)).isEmpty();
    }

    @Test
    @DisplayName("★ 상품이 여러 건이어도 사용자당 알림은 1건 — 파이프라인이 대량 적재해도 폭주하지 않는다")
    void manyProducts_becomeOneNotificationPerUser() {
        checkpoint.initializeIfAbsent(Instant.now().minusSeconds(3600));
        given(audience.notifiableUserIds()).willReturn(List.of(USER_A, USER_B));
        given(productFeed.createdAfter(any(), anyInt())).willReturn(List.of(
                product("상품1", Instant.now().minusSeconds(30)),
                product("상품2", Instant.now().minusSeconds(20)),
                product("상품3", Instant.now().minusSeconds(10))));

        notifier.scanAndNotify();

        assertThat(notifications.findByUser(USER_A, 10)).hasSize(1);
        assertThat(notifications.findByUser(USER_B, 10)).hasSize(1);
        Notification n = notifications.findByUser(USER_A, 10).get(0);
        assertThat(n.title()).contains("3개");
        // 여러 건이면 목록으로 — 상세로 보낼 상품을 하나로 고를 수 없다
        assertThat(n.targetType()).isEqualTo(NotificationTargetType.PRODUCT_LIST);
        assertThat(n.targetId()).isNull();
    }

    @Test
    @DisplayName("새 상품이 하나면 그 상세로 보낸다 — 눌렀을 때 갈 곳이 있어야 한다")
    void singleProduct_targetsItsDetail() {
        checkpoint.initializeIfAbsent(Instant.now().minusSeconds(3600));
        given(audience.notifiableUserIds()).willReturn(List.of(USER_A));
        given(productFeed.createdAfter(any(), anyInt()))
                .willReturn(List.of(new NewProductFeed.NewProduct(77L, "상품", "브랜드", Instant.now().minusSeconds(30))));

        notifier.scanAndNotify();

        Notification n = notifications.findByUser(USER_A, 10).get(0);
        assertThat(n.targetType()).isEqualTo(NotificationTargetType.PRODUCT_DETAIL);
        assertThat(n.targetId()).isEqualTo(77L);
    }

    @Test
    @DisplayName("★ 같은 구간을 다시 스캔해도 중복 알림이 생기지 않는다 (FR-022c)")
    void rescanningSameWindow_createsNoDuplicate() {
        Instant productAt = Instant.now().minusSeconds(30);
        checkpoint.initializeIfAbsent(Instant.now().minusSeconds(3600));
        given(audience.notifiableUserIds()).willReturn(List.of(USER_A));
        given(productFeed.createdAfter(any(), anyInt())).willReturn(List.of(product("상품", productAt)));

        notifier.scanAndNotify();
        notifier.scanAndNotify();   // 같은 상품이 또 보이는 상황

        assertThat(notifications.findByUser(USER_A, 10)).hasSize(1);
    }

    @Test
    @DisplayName("★ 동시에 스캔이 돌아도 중복이 생기지 않는다 — 순차 테스트로는 안 잡히는 race")
    void concurrentScans_createNoDuplicate() throws Exception {
        Instant productAt = Instant.now().minusSeconds(30);
        checkpoint.initializeIfAbsent(Instant.now().minusSeconds(3600));
        given(audience.notifiableUserIds()).willReturn(List.of(USER_A));
        given(productFeed.createdAfter(any(), anyInt())).willReturn(List.of(product("상품", productAt)));

        int threads = 8;
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        for (int i = 0; i < threads; i++) {
            pool.submit(() -> {
                try {
                    start.await();
                    notifier.scanAndNotify();
                } catch (Exception ignored) {
                    // 동시 실행 중 일부가 실패해도 좋다 — 여기서 보는 것은 "중복이 생기지 않는가"다.
                } finally {
                    done.countDown();
                }
            });
        }
        start.countDown();
        assertThat(done.await(30, TimeUnit.SECONDS)).isTrue();
        pool.shutdown();

        assertThat(notifications.findByUser(USER_A, 10))
                .as("유일 제약이 막아야 한다 — 애플리케이션 검사만으로는 여기서 뚫린다")
                .hasSize(1);
    }

    @Test
    @DisplayName("🔴 상품 조회에 실패하면 체크포인트를 전진시키지 않는다 — 그 구간이 영영 안 알려지면 안 된다")
    void feedFailure_doesNotAdvanceCheckpoint() {
        Instant baseline = Instant.now().minusSeconds(3600);
        checkpoint.initializeIfAbsent(baseline);
        willThrow(new IllegalStateException("product-service down"))
                .given(productFeed).createdAfter(any(), anyInt());

        notifier.scanAndNotify();

        assertThat(checkpoint.lastScannedAt())
                .get()
                .satisfies(at -> assertThat(at).isCloseTo(baseline, within(1000)));
    }

    private static org.assertj.core.data.TemporalUnitOffset within(long millis) {
        return new org.assertj.core.data.TemporalUnitWithinOffset(millis, java.time.temporal.ChronoUnit.MILLIS);
    }
}
