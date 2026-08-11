package com.seoulection.product.domain.entity;

import java.math.BigDecimal;

/** 추천 이력 목록에서 사용하는 상품 카탈로그 요약 조회 모델. */
public record ProductCatalogSummary(
        String id,
        String name,
        String category,
        String brand,
        String thumbnailUrl,
        Long mentionCount,
        BigDecimal adRatio,
        /** 판매가(USD). 카탈로그에 값이 없는 상품은 null이다 — 가격 정렬에서 항상 뒤로 밀린다. */
        BigDecimal price
) {
}
