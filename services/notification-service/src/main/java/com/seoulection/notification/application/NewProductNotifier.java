package com.seoulection.notification.application;

import com.seoulection.notification.application.port.NewProductFeed;
import com.seoulection.notification.application.port.NotificationAudience;
import com.seoulection.notification.application.port.PushSender;
import com.seoulection.notification.domain.entity.DeviceRegistration;
import com.seoulection.notification.domain.entity.Notification;
import com.seoulection.notification.domain.entity.NotificationTargetType;
import com.seoulection.notification.domain.entity.NotificationType;
import com.seoulection.notification.domain.repository.DeviceRegistrationRepository;
import com.seoulection.notification.domain.repository.NotificationRepository;
import com.seoulection.notification.domain.repository.ScanCheckpointRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 데이터 파이프라인이 넣은 <b>신규 상품</b>을 찾아 알림을 만들고 보낸다.
 *
 * <p><b>흐름:</b> 체크포인트 이후 상품 조회 → 수신 동의자 조회 → 사용자별 알림 <b>1건</b> 생성 → 발송 → 체크포인트 전진.
 *
 * <p>🔴 <b>상품 1건마다 알림을 만들지 않는다.</b> 파이프라인은 CSV 를 한꺼번에 넣으므로 그렇게 하면
 * 한 사람에게 수십 개가 간다(스펙 Edge Case "알림 폭주"). 한 스캔 구간을 <b>하나의 사건</b>으로 묶는다.
 *
 * <p>🔴 <b>실패하면 체크포인트를 전진시키지 않는다.</b> 먼저 옮기면 그 구간의 상품이 영영 안 알려진다.
 */
@Service
@RequiredArgsConstructor
public class NewProductNotifier {

    private static final Logger log = LoggerFactory.getLogger(NewProductNotifier.class);

    private final NewProductFeed productFeed;
    private final NotificationAudience audience;
    private final PushSender pushSender;
    private final NotificationRepository notifications;
    private final DeviceRegistrationRepository devices;
    private final ScanCheckpointRepository checkpoint;

    /** 한 번에 다루는 상품 수. 파이프라인이 대량으로 넣어도 한 주기에 몰아 처리하지 않는다. */
    @Value("${app.notification.scan-batch-size:100}")
    private int batchSize;

    public void scanAndNotify() {
        Instant scanStartedAt = Instant.now();

        Optional<Instant> since = checkpoint.lastScannedAt();
        if (since.isEmpty()) {
            // 🔴 첫 실행에 "이전 상품 전부"를 알리면 기존 재고가 한꺼번에 나간다.
            //    알리지 않고 기준선만 세운다.
            checkpoint.initializeIfAbsent(scanStartedAt);
            log.info("신규 상품 알림 기준선 설정 — 이번 주기는 알리지 않는다. at={}", scanStartedAt);
            return;
        }

        List<NewProductFeed.NewProduct> newProducts;
        try {
            newProducts = productFeed.createdAfter(since.get(), batchSize);
        } catch (RuntimeException e) {
            // ⚠️ 빈 목록으로 뭉개지 말 것 — 그러면 이 구간의 상품이 영원히 안 알려진다.
            log.error("상품 조회 실패 — 체크포인트를 전진시키지 않는다. since={}", since.get(), e);
            return;
        }

        if (newProducts.isEmpty()) {
            checkpoint.advanceTo(scanStartedAt);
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

        // 이 구간에서 가장 나중에 만들어진 상품 시각까지만 전진한다.
        // scanStartedAt 으로 밀면 조회 직후에 들어온 상품을 건너뛸 수 있다.
        Instant windowEnd = newProducts.stream()
                .map(NewProductFeed.NewProduct::createdAt)
                .max(Comparator.naturalOrder())
                .orElse(scanStartedAt);

        // 🔴 사건 식별자는 **구간**으로 정한다. 같은 구간이 다시 스캔돼도 같은 값이 나와
        //    저장소의 유일 제약이 두 번째를 막는다(FR-022c).
        // 🔴 사건 식별자는 **구간**으로 정한다. 같은 구간이 다시 스캔돼도 같은 값이 나와
        //    저장소의 유일 제약이 두 번째를 막는다(FR-022c).
        String eventKey = "new-products:" + windowEnd;

        // 상품 정보는 여기서 문구·이동대상으로 굳는다. 사용자마다 같으므로 루프 밖에서 한 번만 만든다.
        // (관심사 기반으로 바뀌면 사람마다 달라지므로 그때는 루프 안으로 들어온다.)
        Notification template = Notification.pending(
                null, NotificationType.NEW_PRODUCTS, eventKey,
                titleFor(newProducts), bodyFor(newProducts),
                targetTypeFor(newProducts), targetIdFor(newProducts));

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
                newProducts.size(), userIds.size(), created.size(), windowEnd);
    }

    /** 새 상품이 하나면 그 상세로, 여러 건이면 목록으로 보낸다. */
    private NotificationTargetType targetTypeFor(List<NewProductFeed.NewProduct> products) {
        return products.size() == 1 ? NotificationTargetType.PRODUCT_DETAIL : NotificationTargetType.PRODUCT_LIST;
    }

    private Long targetIdFor(List<NewProductFeed.NewProduct> products) {
        return products.size() == 1 ? products.get(0).productId() : null;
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

    private String titleFor(List<NewProductFeed.NewProduct> products) {
        return products.size() == 1 ? "새 상품이 등록됐어요" : "새 상품 %d개가 등록됐어요".formatted(products.size());
    }

    private String bodyFor(List<NewProductFeed.NewProduct> products) {
        NewProductFeed.NewProduct first = products.get(0); // ⚠️ Java 17 — getFirst()는 21 API다(#16b)
        String head = first.brand() == null || first.brand().isBlank()
                ? first.name() : "%s %s".formatted(first.brand(), first.name());
        return products.size() == 1 ? head : "%s 외 %d개".formatted(head, products.size() - 1);
    }
}
