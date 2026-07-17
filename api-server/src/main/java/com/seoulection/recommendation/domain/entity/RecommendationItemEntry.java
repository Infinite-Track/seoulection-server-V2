package com.seoulection.recommendation.domain.entity;

import com.seoulection.product.domain.entity.ProductCatalogSummary;

/** 추천 아이템과 상품 카탈로그 요약을 결합한 목록 항목. */
public record RecommendationItemEntry(
        RecommendationItem item,
        ProductCatalogSummary product
) {
}
