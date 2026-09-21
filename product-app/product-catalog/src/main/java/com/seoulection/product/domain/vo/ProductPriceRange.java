package com.seoulection.product.domain.vo;

import com.seoulection.product.domain.exception.ProductException;

import java.math.BigDecimal;

/**
 * 상품 목록의 가격 범위(달러). 양 끝을 포함하고({@code min <= price <= max}), 한쪽만 줘도 된다.
 *
 * <p>범위를 하나라도 주면 <b>가격이 없는 상품은 빠진다</b> — "얼마 사이"에 드는지 알 수 없기 때문이다.
 * 가격 정렬에서 가격 없는 상품을 뒤로 미는 것({@link ProductCatalogSort})과는 다르다.
 *
 * @param minPrice 하한. null 이면 제한 없음.
 * @param maxPrice 상한. null 이면 제한 없음.
 */
public record ProductPriceRange(BigDecimal minPrice, BigDecimal maxPrice) {

    public static final ProductPriceRange NONE = new ProductPriceRange(null, null);

    public ProductPriceRange {
        if (minPrice != null && minPrice.signum() < 0) {
            throw invalid("minPrice 음수 minPrice=" + minPrice);
        }
        if (maxPrice != null && maxPrice.signum() < 0) {
            throw invalid("maxPrice 음수 maxPrice=" + maxPrice);
        }
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw invalid("minPrice > maxPrice minPrice=" + minPrice + " maxPrice=" + maxPrice);
        }
    }

    public boolean hasMin() {
        return minPrice != null;
    }

    public boolean hasMax() {
        return maxPrice != null;
    }

    private static ProductException invalid(String detail) {
        return new ProductException(ProductException.Reason.INVALID_PRODUCT_QUERY, detail);
    }
}
