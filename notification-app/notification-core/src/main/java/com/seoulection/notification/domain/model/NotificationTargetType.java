package com.seoulection.notification.domain.model;

/**
 * 알림을 눌렀을 때 갈 곳.
 *
 * <p>⚠️ 문구(title·body)만 있으면 <b>어디로 보낼지를 알 수 없다.</b> 푸시 페이로드의 딥링크도 이 값으로 만든다.
 */
public enum NotificationTargetType {
    /** 상품 상세. {@code targetId} = 상품 식별자. */
    PRODUCT_DETAIL,
    /**
     * 상품 목록. {@code targetId} 는 없다.
     * 🔴 "신상품만" 거르는 화면·API 는 <b>아직 없다</b> — product-app 담당자의 후속 작업이다.
     * 그때까지는 일반 목록으로 보낸다.
     */
    PRODUCT_LIST,
    /** 피부분석 시작 화면. {@code targetId} 는 없다. */
    SKIN_ANALYSIS
}
