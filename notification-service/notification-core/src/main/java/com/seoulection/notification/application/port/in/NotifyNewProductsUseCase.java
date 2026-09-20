package com.seoulection.notification.application.port.in;

/**
 * 신규 상품을 찾아 알림을 만들고 보낸다. 한 번 부르면 한 스캔 구간을 처리한다.
 *
 * <p>⚠️ 구현은 실패해도 체크포인트를 전진시키지 않는다 — 호출자(스케줄러)는 다음 주기에 그냥 다시 부르면 된다.
 */
public interface NotifyNewProductsUseCase {

    void scanAndNotify();
}
