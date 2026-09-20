package com.seoulection.product.domain.entity;

import com.seoulection.product.domain.vo.ProductUrl;

import java.util.List;

import java.math.BigDecimal;

/** 상품 도메인의 기준 정보. 판매 URL은 상품마다 여러 개를 둘 수 있다. */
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
        List<ProductUrl> productUrls
) {
    public ProductCatalog {
        productUrls = productUrls == null ? List.of() : List.copyOf(productUrls);
    }
}
