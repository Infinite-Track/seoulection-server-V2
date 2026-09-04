package com.seoulection.notification.domain.repository;

import java.time.Instant;
import java.util.Optional;

/**
 * "신규 상품을 어디까지 확인했나"를 기억한다.
 *
 * <p>🔴 <b>이게 없으면 매 주기마다 전체 상품을 다시 알린다.</b>
 *
 * <p>⚠️ 처음 실행에는 값이 없다. 그때 "시작 이전 상품 전부"를 알리면 **기존 53건이 한꺼번에 나간다** —
 * 첫 실행은 <b>알리지 않고 현재 시각으로 체크포인트만 세운다</b>(아래 {@code initializeIfAbsent}).
 */
public interface ScanCheckpointRepository {

    Optional<Instant> lastScannedAt();

    /** 값이 없을 때만 세운다. 이미 있으면 건드리지 않는다. */
    void initializeIfAbsent(Instant now);

    /** 🔴 알림 <b>생성까지 성공한 뒤에만</b> 전진시킨다. 먼저 옮기면 그 구간의 상품이 영영 안 알려진다. */
    void advanceTo(Instant scannedAt);
}
