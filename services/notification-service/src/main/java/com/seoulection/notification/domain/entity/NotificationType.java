package com.seoulection.notification.domain.entity;

/**
 * 알림의 종류. 문구와 화면 이동 대상을 이걸로 정한다.
 *
 * <p>⚠️ 종류를 늘릴 때마다 <b>원 사건 식별자를 무엇으로 삼을지</b>를 함께 정해야 한다
 * (contracts/notification-events.md). 그게 없으면 중복 방지가 성립하지 않는다.
 */
public enum NotificationType {
    /** 데이터 파이프라인이 새 상품을 넣었다. 사건 식별자는 "그 스캔 구간"이다 — 상품 1건이 아니다. */
    NEW_PRODUCTS
}
