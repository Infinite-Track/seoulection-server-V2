package com.seoulection.notification.adapter.in.scheduler;

import com.seoulection.notification.application.port.in.NotifyNewProductsUseCase;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 신규 상품 스캔을 주기적으로 돌린다.
 *
 * <p><b>왜 폴링인가:</b> 상품은 데이터 파이프라인이 DB 에 직접 넣는다 — 앱을 거치지 않으므로
 * "저장됨" 사건을 발행할 지점이 없다. 메시지 브로커도 아직 없다.
 *
 * <p>⚠️ <b>스캔이 실패해도 스케줄러는 죽지 않아야 한다.</b> Spring 의 스케줄러는 예외가 나면
 * 그 작업을 <b>다시 잡지 않는다</b> — 한 번 터지면 알림이 영영 멈춘다. 그래서 여기서 삼킨다.
 * 실패 시 체크포인트가 안 움직이므로 다음 주기가 같은 구간을 다시 시도한다.
 *
 * <p>⚠️ 인스턴스를 여러 대로 늘리면 <b>같은 스캔이 동시에 돈다.</b> 지금은 중복 알림을
 * 저장소 유일 제약이 막아주지만(FR-022c), 인스턴스가 늘면 잠금이 필요하다.
 */
@Component
@RequiredArgsConstructor
public class NewProductScanScheduler {

    private static final Logger log = LoggerFactory.getLogger(NewProductScanScheduler.class);

    private final NotifyNewProductsUseCase notifier;

    @Scheduled(
            fixedDelayString = "${app.notification.scan-interval:PT10M}",
            initialDelayString = "${app.notification.scan-initial-delay:PT1M}")
    public void scan() {
        try {
            notifier.scanAndNotify();
        } catch (RuntimeException e) {
            log.error("신규 상품 스캔 실패 — 다음 주기에 다시 시도한다", e);
        }
    }
}
