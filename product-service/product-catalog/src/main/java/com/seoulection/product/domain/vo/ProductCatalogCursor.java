package com.seoulection.product.domain.vo;

import java.math.BigDecimal;

/**
 * 상품 목록의 다음 페이지 시작점.
 *
 * <p>{@code sortKey}는 가격 정렬에서만 채워진다({@link ProductCatalogSort#sortKeyOf}). 기본 정렬은
 * id만으로 순서가 정해지므로 null이다 — 정렬을 안 쓰던 시절 발급된 커서(=id만 들어 있는 커서)도
 * 그대로 해석된다.
 */
public record ProductCatalogCursor(
        String productId,
        BigDecimal sortKey
) {
    public ProductCatalogCursor(String productId) {
        this(productId, null);
    }
}
