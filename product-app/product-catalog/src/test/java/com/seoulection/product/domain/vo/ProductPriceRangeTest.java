package com.seoulection.product.domain.vo;

import com.seoulection.product.domain.exception.ProductException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductPriceRangeTest {

    @Test
    @DisplayName("한쪽만 주거나 양 끝이 같아도 된다")
    void accepts_oneSidedAndEqualBounds() {
        assertThat(new ProductPriceRange(new BigDecimal("5"), null).hasMax()).isFalse();
        assertThat(new ProductPriceRange(null, new BigDecimal("5")).hasMin()).isFalse();
        assertThat(new ProductPriceRange(new BigDecimal("5"), new BigDecimal("5.00")).hasMin()).isTrue();
        assertThat(ProductPriceRange.NONE.hasMin() || ProductPriceRange.NONE.hasMax()).isFalse();
    }

    @Test
    @DisplayName("최소가 최대보다 크면 조용히 뒤집지 않고 400으로 거절한다")
    void rejects_invertedRange() {
        assertThatThrownBy(() -> new ProductPriceRange(new BigDecimal("30"), new BigDecimal("10")))
                .isInstanceOfSatisfying(ProductException.class, e ->
                        assertThat(e.reason()).isEqualTo(ProductException.Reason.INVALID_PRODUCT_QUERY));
    }

    @Test
    @DisplayName("음수 가격은 거절한다")
    void rejects_negative() {
        assertThatThrownBy(() -> new ProductPriceRange(new BigDecimal("-1"), null))
                .isInstanceOf(ProductException.class);
        assertThatThrownBy(() -> new ProductPriceRange(null, new BigDecimal("-0.01")))
                .isInstanceOf(ProductException.class);
    }
}
