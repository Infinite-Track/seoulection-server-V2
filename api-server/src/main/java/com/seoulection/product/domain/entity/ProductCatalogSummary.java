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
        BigDecimal adRatio
) {
}
