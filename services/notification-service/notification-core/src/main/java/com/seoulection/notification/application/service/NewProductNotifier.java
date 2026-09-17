package com.seoulection.notification.application.service;

import com.seoulection.notification.application.port.out.NewProductFeed;
import com.seoulection.notification.application.port.out.NewProductFeed.NewProduct;
import com.seoulection.notification.application.port.out.NewProductFeed.NewProductBatch;
import com.seoulection.notification.application.port.out.NotificationAudience;
import com.seoulection.notification.application.port.out.PushSender;
import com.seoulection.notification.domain.model.DeviceRegistration;
import com.seoulection.notification.domain.model.Notification;
import com.seoulection.notification.domain.model.NotificationTargetType;
import com.seoulection.notification.domain.model.NotificationType;
import com.seoulection.notification.application.port.in.NotifyNewProductsUseCase;
import com.seoulection.notification.application.port.out.DeviceRegistrationRepository;
import com.seoulection.notification.application.port.out.NotificationRepository;
import com.seoulection.notification.application.port.out.ScanCheckpointRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 데이터 파이프라인이 넣은 <b>신규 상품</b>을 찾아 알림을 만들고 보낸다.
 * 피드 계약: {@code specs/006-gateway-msa-split/contracts/notification-feeds.md} "product → notification".
 *
 * <p><b>흐름:</b> 체크포인트 이후 상품 조회 → 수신 동의자 조회 → 사용자별 알림 <b>1건</b> 생성 → 체크포인트 전진 → 발송.
 *
 * <p>🔴 <b>상품 1건마다 알림을 만들지 않는다.</b> 파이프라인은 CSV 를 한꺼번에 넣으므로 그렇게 하면
 * 한 사람에게 수십 개가 간다(스펙 Edge Case "알림 폭주"). 한 스캔 구간을 <b>하나의 사건</b>으로 묶는다.
 *
 * <p>🔴 <b>실패하면 체크포인트를 전진시키지 않는다.</b> 먼저 옮기면 그 구간의 상품이 영영 안 알려진다.
 *
 * <p>🔴 <b>이 클래스는 자기 시계를 쓰지 않는다.</b> 체크포인트(기준선 포함)는 전부 상품 서비스가 준 {@code until} 로만
 * 움직인다. 피드의 시각은 product DB 의 시계라, 자기 시계와 섞으면 두 서비스의 시계 차이만큼 상품을 건너뛰거나
 * 다시 알린다.
 */
@Service
@RequiredArgsConstructor
public class NewProductNotifier implements NotifyNewProductsUseCase {

    private static final Logger log = LoggerFactory.getLogger(NewProductNotifier.class);

    /**
     * 피드에서 받아올 상품 수. <b>1이면 충분하다</b> — 알릴 개수는 {@code totalCount} 가, 전진할 시각은 {@code until} 이
     * 따로 오고(계약), 문구("첫 상품 외 N-1개")와 상세 이동(1건일 때)에 쓰는 것은 첫 상품뿐이다.
     * ⚠️ 부수 효과로 "상품이 2건 이상이면 늘 {@code items} 가 {@code totalCount} 보다 적다" — {@code items} 수를
     * 개수로 잘못 쓰는 회귀가 생기면 평소 운영에서 곧바로 드러난다.
     */
    static final int FEED_PREVIEW_LIMIT = 1;

    /**
     * 첫 실행 기준선을 잡을 때의 {@code since}. 어떤 상품 시각보다도 과거라, 응답의 {@code until} 이
     * "상품 서비스가 지금까지 본 것 전부"의 끝이 된다(계약 "호출자 규칙" 4).
     */
    static final Instant BASELINE_SINCE = Instant.EPOCH;

    private final NewProductFeed productFeed;
    private final NotificationAudience audience;
    private final PushSender pushSender;
    private final NotificationRepository notifications;
    private final DeviceRegistrationRepository devices;
    private final ScanCheckpointRepository checkpoint;

    @Override
    public void scanAndNotify() {
        Optional<Instant> since = checkpoint.lastScannedAt();
        if (since.isEmpty()) {
            establishBaseline();
            return;
        }

        NewProductBatch batch;
        try {
            batch = productFeed.createdAfter(since.get(), FEED_PREVIEW_LIMIT);
        } catch (RuntimeException e) {
            // ⚠️ 빈 목록으로 뭉개지 말 것 — 그러면 이 구간의 상품이 영원히 안 알려진다.
            log.error("상품 조회 실패 — 체크포인트를 전진시키지 않는다. since={}", since.get(), e);
            return;
        }

        if (batch.isEmpty()) {
            // 매칭 0건이면 until == since 라 사실상 제자리다. 그래도 until 로 옮기는 것이 규칙이다(자기 시계 금지).
            checkpoint.advanceTo(batch.until());
            return;
        }

        List<Long> userIds;
        try {
            // ⚠️ 발송 직전에 묻는다. 사건 시점에만 확인하면 그 사이 철회한 사용자에게 발송된다.
            userIds = audience.notifiableUserIds();
        } catch (RuntimeException e) {
            log.error("수신 대상 조회 실패 — 체크포인트를 전진시키지 않는다", e);
            return;
        }

        // 🔴 전진할 시각은 **until**(매칭 전체의 최대)이다. items 의 최대 시각으로 전진하면 limit 초과분을
        //    영영 건너뛴다(한 번에 적재된 상품은 같은 시각일 수 있다)(계약 "왜 totalCount 와 until 인가").
        Instant windowEnd = batch.until();

        // 🔴 사건 식별자는 **구간**으로 정한다. 같은 구간이 다시 스캔돼도 같은 값이 나와
        //    저장소의 유일 제약이 두 번째를 막는다(FR-022c).
        String eventKey = "new-products:" + windowEnd;

        // 상품 정보는 여기서 문구·이동대상으로 굳는다. 사용자마다 같으므로 루프 밖에서 한 번만 만든다.
        // (관심사 기반으로 바뀌면 사람마다 달라지므로 그때는 루프 안으로 들어온다.)
        Notification template = Notification.pending(
                null, NotificationType.NEW_PRODUCTS, eventKey,
                titleFor(batch), bodyFor(batch),
                targetTypeFor(batch), targetIdFor(batch));

        // ── 1단계: 생성. 한 트랜잭션. 🔴 여기서 푸시를 보내지 않는다 —
        //    외부 발송은 되돌릴 수 없는데 트랜잭션은 되돌아간다.
        List<Notification> created = notifications.saveAllIfNew(
                userIds.stream().map(template::forUser).toList());

        // 기기 목록도 한 번에 읽어둔다. 발송 단계에서 사용자마다 조회하면 N번 쿼리가 된다.
        Map<Long, List<DeviceRegistration>> devicesByUser = devices.activeOf(userIds);

        // 생성이 끝났으면 전진시킨다. 발송 실패는 알림 행을 되돌리지 않으므로
        // 사용자는 앱을 열면 목록에서 볼 수 있다(FR-021 의 정신).
        checkpoint.advanceTo(windowEnd);

        // ── 2단계: 발송. **트랜잭션 밖**이다.
        for (Notification notification : created) {
            deliver(notification, devicesByUser.getOrDefault(notification.userId(), List.of()));
        }

        log.info("신규 상품 알림: 상품 {}건 → 사용자 {}명 중 {}건 생성. windowEnd={}",
                batch.totalCount(), userIds.size(), created.size(), windowEnd);
    }

    /**
     * 🔴 첫 실행에 "이전 상품 전부"를 알리면 기존 재고가 한꺼번에 나간다 → 알리지 않고 기준선만 세운다.
     *
     * <p>기준선은 자기 시계({@code Instant.now()})가 아니라 <b>상품 서비스가 준 {@code until}</b> 이다.
     * 피드의 시각({@code createdAt})은 상품 서비스·파이프라인 쪽 값이라, 자기 시계로 기준선을 잡으면 두 시계의
     * 차이만큼 <b>기존 카탈로그가 다음 주기에 "새 상품"이 되거나 새 상품을 건너뛴다.</b> 지금 카탈로그의 최대 시각을
     * 기준선으로 삼으면 그 차이가 사라지고, 기존 카탈로그 전체가 "이미 본 것"이 된다.
     *
     * <p>⚠️ 조회가 실패하면 기준선을 세우지 않는다(체크포인트 없음 유지) — 다음 주기에 다시 시도한다.
     */
    private void establishBaseline() {
        Instant baseline;
        try {
            baseline = productFeed.createdAfter(BASELINE_SINCE, FEED_PREVIEW_LIMIT).until();
        } catch (RuntimeException e) {
            log.error("신규 상품 기준선 조회 실패 — 기준선 없이 다음 주기에 다시 시도한다", e);
            return;
        }
        checkpoint.initializeIfAbsent(baseline);
        log.info("신규 상품 알림 기준선 설정 — 이번 주기는 알리지 않는다. until={}", baseline);
    }

    /** 새 상품이 하나면 그 상세로, 여러 건이면 목록으로 보낸다. */
    private NotificationTargetType targetTypeFor(NewProductBatch batch) {
        return batch.totalCount() == 1 ? NotificationTargetType.PRODUCT_DETAIL : NotificationTargetType.PRODUCT_LIST;
    }

    /**
     * ⚠️ 상품 서비스가 준 {@code productId}(지금 카탈로그의 id)를 그대로 쓴다. 파이프라인이 카탈로그를 재생성하면
     * id 가 다시 매겨져(asin 만 유지된다) 옛 알림의 상세 링크가 다른 상품·없는 상품을 가리킬 수 있다 —
     * {@code product_like} 도 같은 id 를 쓰므로 이번엔 따른다(2026-09-11 리더 결정 R3).
     */
    private String targetIdFor(NewProductBatch batch) {
        return batch.totalCount() == 1 ? batch.items().getFirst().productId() : null;
    }

    /**
     * 사용자의 살아 있는 기기 전부로 보낸다.
     *
     * <p>🔴 한 기기의 실패가 나머지를 막지 않는다(FR-022b). 발송 실패는 알림 <b>생성</b>을 되돌리지 않는다 —
     * 알림 목록에는 남아 있어야 사용자가 앱에서 볼 수 있다.
     *
     * <p>⚠️ <b>트랜잭션 밖에서 부른다.</b> 외부 호출을 트랜잭션 안에 넣으면 제공자가 느릴 때
     * DB 트랜잭션이 그만큼 열려 있고, 롤백되면 "푸시는 갔는데 알림은 없는" 상태가 된다.
     */
    private void deliver(Notification notification, List<DeviceRegistration> userDevices) {
        for (DeviceRegistration device : userDevices) {
            PushSender.Result result = pushSender.send(device, notification);
            if (result == PushSender.Result.TOKEN_INVALID) {
                // 앱 삭제 등으로 죽은 토큰. 정리하지 않으면 매번 실패하며 제공자 한도를 갉아먹는다.
                devices.revoke(device.id());
            }
        }
    }

    /** 🔴 개수는 {@code totalCount} 다 — {@code items} 는 앞부분일 뿐이다(계약 "호출자 규칙" 2). */
    private String titleFor(NewProductBatch batch) {
        return batch.totalCount() == 1 ? "새 상품이 등록됐어요" : "새 상품 %d개가 등록됐어요".formatted(batch.totalCount());
    }

    private String bodyFor(NewProductBatch batch) {
        NewProduct first = batch.items().getFirst();
        String head = first.brand() == null || first.brand().isBlank()
                ? first.name() : "%s %s".formatted(first.brand(), first.name());
        return batch.totalCount() == 1 ? head : "%s 외 %d개".formatted(head, batch.totalCount() - 1);
    }
}
