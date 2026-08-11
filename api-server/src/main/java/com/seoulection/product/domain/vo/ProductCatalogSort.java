package com.seoulection.product.domain.vo;

import com.seoulection.product.domain.exception.ProductException;

import java.math.BigDecimal;
import java.util.Locale;

/**
 * 상품 목록 정렬 기준. 프론트의 정렬 칩(Best match / Price)과 1:1로 대응한다.
 *
 * <p>커서 페이지네이션이 걸려 있어 정렬은 <b>결정적</b>이어야 한다 — 정렬 키가 같은 상품끼리는
 * 항상 id 오름차순으로 끊는다. 그래서 각 정렬은 (sortKey, id) 두 값으로 위치가 완전히 정해진다.
 *
 * <p>가격이 없는 상품(price is null)은 <b>어느 방향이든 뒤로</b> 민다. 그러려면 정렬 키가
 * 오름차순에서는 아주 큰 값, 내림차순에서는 아주 작은 값이어야 한다 — {@link #sortKeyOf}가
 * 그 치환을 맡고, 같은 식(coalesce)을 쿼리도 쓴다. 두 곳이 어긋나면 커서가 상품을 건너뛴다.
 */
public enum ProductCatalogSort {

    /** 기본 — 카탈로그 id 오름차순(정렬을 지정하지 않았을 때의 "Best match"). */
    DEFAULT,
    PRICE_ASC,
    PRICE_DESC;

    /** price NUMERIC(10,2)가 가질 수 있는 값 밖에 둬야 실제 가격과 섞이지 않는다. */
    public static final BigDecimal NULL_PRICE_LAST_ASC = new BigDecimal("99999999.99");
    public static final BigDecimal NULL_PRICE_LAST_DESC = new BigDecimal("-1");

    public static ProductCatalogSort from(String value) {
        if (value == null || value.isBlank()) {
            return DEFAULT;
        }
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "best_match", "default" -> DEFAULT;
            case "price_asc" -> PRICE_ASC;
            case "price_desc" -> PRICE_DESC;
            default -> throw new ProductException(
                    ProductException.Reason.INVALID_PRODUCT_QUERY,
                    "지원하지 않는 상품 정렬 sort=" + value
            );
        };
    }

    public boolean isByPrice() {
        return this == PRICE_ASC || this == PRICE_DESC;
    }

    /** 이 정렬에서 상품이 놓이는 위치를 나타내는 값. 커서에 실려 다음 페이지의 시작점이 된다. */
    public BigDecimal sortKeyOf(BigDecimal price) {
        if (!isByPrice()) {
            return null;
        }
        if (price != null) {
            return price;
        }
        return this == PRICE_ASC ? NULL_PRICE_LAST_ASC : NULL_PRICE_LAST_DESC;
    }
}
