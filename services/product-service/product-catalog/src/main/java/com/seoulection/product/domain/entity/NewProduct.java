package com.seoulection.product.domain.entity;

import java.time.Instant;

/**
 * 카탈로그에 새로 발행된 상품.
 *
 * <p>{@code createdAt} 은 파이프라인이 채우는 "카탈로그 최초 발행 시각"이다. 카탈로그를 재생성해도 유지되어야 한다는
 * 전제는 파이프라인과의 계약이다(notification-feeds.md). {@code productId} 는 지금 카탈로그의 id 다.
 */
public record NewProduct(
        String productId,
        String asin,
        String name,
        String brand,
        Instant createdAt
) {
}
