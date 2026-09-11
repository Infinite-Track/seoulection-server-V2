package com.seoulection.product.presentation.dto.response;

import com.seoulection.product.application.dto.NewProductFeedResult;

import java.time.Instant;
import java.util.List;

/**
 * 내부 API 응답 — {@code ApiResponse} 로 감싸지 않은 raw JSON 이다(서비스 간 계약, 공개 API 와 섞지 않는다).
 * 계약 원문: {@code specs/006-gateway-msa-split/contracts/notification-feeds.md}.
 *
 * <p>⚠️ 필드명이 곧 계약이다. 소비자(notification-service)가 이 이름으로 파싱한다 — 바꾸면 양쪽을 같이 바꿀 것.
 * {@code productId} 는 문자열이다({@code products_catalog.id} 가 varchar). {@code asin} 은 null 일 수 있다.
 */
public record NewProductFeedResponse(
        long totalCount,
        Instant until,
        List<Item> items
) {
    public record Item(
            String productId,
            String asin,
            String name,
            String brand,
            Instant createdAt
    ) {
        static Item from(NewProductFeedResult.Item item) {
            return new Item(item.productId(), item.asin(), item.name(), item.brand(), item.createdAt());
        }
    }

    public static NewProductFeedResponse from(NewProductFeedResult result) {
        return new NewProductFeedResponse(
                result.totalCount(),
                result.until(),
                result.items().stream().map(Item::from).toList());
    }
}
