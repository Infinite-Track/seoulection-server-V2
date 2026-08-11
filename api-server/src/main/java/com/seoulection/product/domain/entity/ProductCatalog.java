package com.seoulection.product.domain.entity;

import com.seoulection.product.domain.vo.ProductUrl;

import java.math.BigDecimal;

/** 상품 도메인의 기준 정보. 판매 URL은 선택적으로 포함된다. */
public record ProductCatalog(
        String id,
        String name,
        String brand,
        String category,
        String thumbnailUrl,
        Long mentionCount,
        BigDecimal adRatio,
        BigDecimal price,
        String content,
        ProductUrl productUrl
) {
}
