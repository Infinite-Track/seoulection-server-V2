package com.seoulection.notification;

import com.seoulection.notification.application.service.NewProductNotifier;
import com.seoulection.notification.application.port.out.NewProductFeed;
import com.seoulection.notification.application.port.out.NewProductFeed.NewProduct;
import com.seoulection.notification.application.port.out.NewProductFeed.NewProductBatch;
import com.seoulection.notification.application.port.out.NotificationAudience;
import com.seoulection.notification.domain.model.Notification;
import com.seoulection.notification.domain.model.NotificationTargetType;
import com.seoulection.notification.application.port.out.NotificationRepository;
import com.seoulection.notification.application.port.out.ScanCheckpointRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willReturn;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 신규 상품 알림의 핵심 동작.
 *
 * <p>상품·사용자는 다른 서비스 소유라 포트를 스텁한다 — 그게 실제 구조이기도 하다(FR-023a).
 * 스텁의 모양은 product·identity 내부 API 계약({@code contracts/notification-feeds.md})을 따른다.
 *
 * <p>⚠️ 시각은 전부 <b>고정값</b>이고 일부러 "지금"과 멀리 떨어뜨렸다. 알림 서비스가 자기 시계로 체크포인트를
 * 움직이면 단언이 즉시 깨지게 하려는 것이다(체크포인트는 product 가 준 {@code until} 로만 움직여야 한다).
 * 마이크로초까지만 쓴다 — DB 컬럼이 {@code timestamp(6)} 이다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class NewProductNotifierTest {

    private static final Long USER_A = 1001L;
    private static final Long USER_B = 1002L;

    /** 기존 체크포인트. 알림 서비스의 시계와 무관한 과거 값. */
    private static final Instant CHECKPOINT = Instant.parse("2021-03-04T05:06:07.123456Z");

    @Autowired
    NewProductNotifier notifier;

    @Autowired
    NotificationRepository notifications;

    @Autowired
    ScanCheckpointRepository checkpoint;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @MockitoBean
    NewProductFeed productFeed;

    @MockitoBean
    NotificationAudience audience;

    /**
     * ⚠️ 테스트가 같은 컨테이너·같은 DB 를 공유한다. 비우지 않으면 앞 테스트가 만든 알림이 남아
     * "빈 목록" 단언이 엉뚱하게 실패한다(2026-09-02 실측).
     * 🔴 {@code @Transactional} 롤백으로는 안 된다 — 동시성 테스트가 <b>실제 커밋</b>을 필요로 한다(#34).
     */
    @BeforeEach
    void clearTables() {
        jdbcTemplate.execute("truncate table notification, device_registration, scan_checkpoint");
    }

    private static NewProduct product(String id, String name, Instant createdAt) {
        return new NewProduct(id, "ASIN-" + id, name, "브랜드", createdAt);
    }

    private static NewProductBatch batch(long totalCount, Instant until, NewProduct... items) {
        return new NewProductBatch(totalCount, until, List.of(items));
    }

    @Test
    @DisplayName("★ 첫 실행은 알리지 않고, 기준선을 product 가 준 until 로 세운다 — 자기 시계가 아니다")
    void firstRun_setsBaselineFromFeedUntil_withoutNotifying() {
        Instant catalogEnd = Instant.parse("2020-01-02T03:04:05.678901Z");
        given(productFeed.createdAfter(eq(Instant.EPOCH), anyInt()))
                .willReturn(batch(53, catalogEnd, product("1", "기존 상품", catalogEnd)));

        notifier.scanAndNotify();

        // 기준선 = 에포크 이후 전체의 until. Instant.now() 로 세우면 이 단언이 깨진다.
        assertThat(checkpoint.lastScannedAt()).contains(catalogEnd);
        // 기존 카탈로그 53건은 "이미 본 것" — 아무에게도 알리지 않는다. 동의자 조회조차 하지 않는다.
        assertThat(notifications.findByUser(USER_A, 10)).isEmpty();
        verifyNoInteractions(audience);
    }

    @Test
    @DisplayName("🔴 첫 실행에 기준선 조회가 실패하면 기준선을 세우지 않는다 — 다음 주기에 다시 시도한다")
    void firstRun_feedFailure_leavesNoBaseline_andRetriesNextCycle() {
        willThrow(new IllegalStateException("product-service down"))
                .given(productFeed).createdAfter(any(), anyInt());

        notifier.scanAndNotify();

        // 자기 시계로 대신 세우면 안 된다 — 파이프라인이 넣은 시각과 섞여 기존 상품이 "새 상품"이 되거나 새 상품을 놓친다.
        assertThat(checkpoint.lastScannedAt()).isEmpty();

        Instant catalogEnd = Instant.parse("2020-05-06T07:08:09Z");
        // ⚠️ willReturn(...).given(...) 형태여야 한다 — given(mock.call()) 은 스텁을 만들며 위의 throw 스텁을 실제로 부른다.
        willReturn(batch(0, catalogEnd)).given(productFeed).createdAfter(eq(Instant.EPOCH), anyInt());

        notifier.scanAndNotify();

        assertThat(checkpoint.lastScannedAt()).contains(catalogEnd);
    }

    @Test
    @DisplayName("★ 상품이 여러 건이어도 사용자당 알림은 1건 — 개수는 totalCount, 전진은 until 로 (items 수·items 최대 시각이 아니다)")
    void manyProducts_oneNotificationPerUser_countFromTotal_advanceToUntil() {
        checkpoint.initializeIfAbsent(CHECKPOINT);
        Instant firstItemAt = Instant.parse("2021-03-04T06:00:00Z");
        // until 은 items 의 최대 시각보다 **나중**이다 — limit 뒤쪽 상품이 더 늦게 들어온 경우(계약 "왜 until 인가").
        Instant until = Instant.parse("2021-03-04T07:00:00.000001Z");
        given(audience.notifiableUserIds()).willReturn(List.of(USER_A, USER_B));
        given(productFeed.createdAfter(eq(CHECKPOINT), anyInt()))
                .willReturn(batch(250, until, product("11", "상품1", firstItemAt)));

        notifier.scanAndNotify();

        assertThat(notifications.findByUser(USER_A, 10)).hasSize(1);
        assertThat(notifications.findByUser(USER_B, 10)).hasSize(1);
        Notification n = notifications.findByUser(USER_A, 10).getFirst();
        assertThat(n.title()).isEqualTo("새 상품 250개가 등록됐어요");
        assertThat(n.body()).isEqualTo("브랜드 상품1 외 249개");
        // 여러 건이면 목록으로 — 상세로 보낼 상품을 하나로 고를 수 없다
        assertThat(n.targetType()).isEqualTo(NotificationTargetType.PRODUCT_LIST);
        assertThat(n.targetId()).isNull();

        // 🔴 체크포인트는 until 이다. items 의 최대(firstItemAt)로 옮기면 나머지 249건 중 뒤쪽을 영영 건너뛴다.
        assertThat(checkpoint.lastScannedAt()).contains(until);

        // 다음 주기는 그 until 부터 묻는다.
        given(productFeed.createdAfter(eq(until), anyInt())).willReturn(batch(0, until));
        notifier.scanAndNotify();
        verify(productFeed).createdAfter(eq(until), anyInt());
        assertThat(notifications.findByUser(USER_A, 10)).hasSize(1);
    }

    @Test
    @DisplayName("새 상품이 하나면 그 상세로 보낸다 — targetId 는 product 가 준 문자열 id 그대로")
    void singleProduct_targetsItsDetail_withStringId() {
        checkpoint.initializeIfAbsent(CHECKPOINT);
        Instant at = Instant.parse("2021-03-04T06:00:00Z");
        given(audience.notifiableUserIds()).willReturn(List.of(USER_A));
        given(productFeed.createdAfter(eq(CHECKPOINT), anyInt()))
                // asin·brand 가 null 이어도 된다 — 알림은 productId·name·brand 만 쓴다(계약: asin 은 키가 아니고 null 가능).
                .willReturn(batch(1, at, new NewProduct("prd-77", null, "세럼", null, at)));

        notifier.scanAndNotify();

        Notification n = notifications.findByUser(USER_A, 10).getFirst();
        assertThat(n.title()).isEqualTo("새 상품이 등록됐어요");
        assertThat(n.body()).isEqualTo("세럼");   // 브랜드가 없으면 이름만
        assertThat(n.targetType()).isEqualTo(NotificationTargetType.PRODUCT_DETAIL);
        // 숫자가 아닌 id 도 그대로 저장된다(V2 로 target_id 가 varchar 가 됐다).
        assertThat(n.targetId()).isEqualTo("prd-77");
    }

    @Test
    @DisplayName("새 상품이 없으면 알리지 않고, 체크포인트는 until(= since)에 머문다")
    void noNewProducts_notifiesNobody() {
        checkpoint.initializeIfAbsent(CHECKPOINT);
        given(productFeed.createdAfter(eq(CHECKPOINT), anyInt())).willReturn(batch(0, CHECKPOINT));

        notifier.scanAndNotify();

        assertThat(checkpoint.lastScannedAt()).contains(CHECKPOINT);
        verifyNoInteractions(audience);
    }

    @Test
    @DisplayName("★ 같은 구간을 다시 스캔해도 중복 알림이 생기지 않는다 (FR-022c)")
    void rescanningSameWindow_createsNoDuplicate() {
        Instant until = Instant.parse("2021-03-04T06:00:00Z");
        checkpoint.initializeIfAbsent(CHECKPOINT);
        given(audience.notifiableUserIds()).willReturn(List.of(USER_A));
        // 체크포인트와 무관하게 같은 구간이 또 보이는 상황(any())
        given(productFeed.createdAfter(any(), anyInt())).willReturn(batch(1, until, product("1", "상품", until)));

        notifier.scanAndNotify();
        notifier.scanAndNotify();

        assertThat(notifications.findByUser(USER_A, 10)).hasSize(1);
    }

    @Test
    @DisplayName("★ 동시에 스캔이 돌아도 중복이 생기지 않는다 — 순차 테스트로는 안 잡히는 race")
    void concurrentScans_createNoDuplicate() throws Exception {
        Instant until = Instant.parse("2021-03-04T06:00:00Z");
        checkpoint.initializeIfAbsent(CHECKPOINT);
        given(audience.notifiableUserIds()).willReturn(List.of(USER_A));
        given(productFeed.createdAfter(any(), anyInt())).willReturn(batch(1, until, product("1", "상품", until)));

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
        checkpoint.initializeIfAbsent(CHECKPOINT);
        willThrow(new IllegalStateException("product-service down"))
                .given(productFeed).createdAfter(any(), anyInt());

        notifier.scanAndNotify();

        assertThat(checkpoint.lastScannedAt()).contains(CHECKPOINT);
        verifyNoInteractions(audience);
    }

    @Test
    @DisplayName("🔴 수신 대상 조회에 실패하면 알림도 만들지 않고 체크포인트도 그대로 — '대상 없음'으로 뭉개지 않는다")
    void audienceFailure_createsNothing_andDoesNotAdvance() {
        Instant until = Instant.parse("2021-03-04T06:00:00Z");
        checkpoint.initializeIfAbsent(CHECKPOINT);
        given(productFeed.createdAfter(eq(CHECKPOINT), anyInt())).willReturn(batch(1, until, product("1", "상품", until)));
        willThrow(new IllegalStateException("identity down")).given(audience).notifiableUserIds();

        notifier.scanAndNotify();

        assertThat(checkpoint.lastScannedAt()).contains(CHECKPOINT);
        assertThat(jdbcTemplate.queryForObject("select count(*) from notification", Long.class)).isZero();
    }

    @Test
    @DisplayName("동의자가 없으면 알림 0건, 체크포인트는 전진한다 — 나중에 동의한 사람에게 옛 상품을 몰아 보내지 않는다")
    void noConsentingUsers_createsNothing_butAdvances() {
        Instant until = Instant.parse("2021-03-04T06:00:00Z");
        checkpoint.initializeIfAbsent(CHECKPOINT);
        given(productFeed.createdAfter(eq(CHECKPOINT), anyInt())).willReturn(batch(1, until, product("1", "상품", until)));
        given(audience.notifiableUserIds()).willReturn(List.of());

        notifier.scanAndNotify();

        assertThat(jdbcTemplate.queryForObject("select count(*) from notification", Long.class)).isZero();
        assertThat(checkpoint.lastScannedAt()).contains(until);
        verify(productFeed, never()).createdAfter(eq(Instant.EPOCH), anyInt()); // 기준선 경로를 타지 않았다
    }
}
