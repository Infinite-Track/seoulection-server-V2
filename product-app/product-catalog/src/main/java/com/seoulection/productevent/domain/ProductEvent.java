package com.seoulection.productevent.domain;

import java.time.Instant;

/**
 * 사용자가 상품에 한 행동 한 건 — 무엇을(eventType) 어디서(source) 했는지.
 *
 * <p>{@code recommendationItemId} 는 추천에서 넘어온 경우에만 채워진다(상품 상세에서 누르면 null).
 * 추천이 실제로 눌렸는지를 역산하는 유일한 연결고리라서 null 을 허용한 채로 남긴다.
 */
public record ProductEvent(
        Long userId,
        String productId,
        Long recommendationItemId,
        ProductEventType eventType,
        ProductEventSource source,
        Instant occurredAt
) {
}
