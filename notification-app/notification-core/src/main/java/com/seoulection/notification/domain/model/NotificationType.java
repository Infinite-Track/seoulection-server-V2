package com.seoulection.notification.domain.model;

/**
 * 알림의 종류. 문구와 화면 이동 대상을 이걸로 정한다.
 *
 * <p>⚠️ 종류를 늘릴 때마다 <b>원 사건 식별자를 무엇으로 삼을지</b>를 함께 정해야 한다
 * (contracts/notification-events.md). 그게 없으면 중복 방지가 성립하지 않는다.
 */
public enum NotificationType {
    /** 데이터 파이프라인이 새 상품을 넣었다. 사건 식별자는 "그 스캔 구간"이다 — 상품 1건이 아니다. */
    NEW_PRODUCTS,
    /**
     * 마지막 피부분석이 오래돼 다시 분석할 수 있다(skin.analysis.expired.v1). 사건 식별자는 "그 리포트의 몇 번째 재알림"이다 —
     * 이벤트의 eventId 가 아니다(발행자가 같은 재알림을 새 eventId 로 다시 낼 수 있다).
     */
    SKIN_ANALYSIS_REMINDER
}
