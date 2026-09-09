package com.seoulection.product.domain.vo;

import com.seoulection.product.domain.exception.ProductException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductCatalogSortTest {

    @Test
    @DisplayName("정렬을 지정하지 않으면 기본 정렬이다")
    void from_blankIsDefault() {
        assertThat(ProductCatalogSort.from(null)).isEqualTo(ProductCatalogSort.DEFAULT);
        assertThat(ProductCatalogSort.from("  ")).isEqualTo(ProductCatalogSort.DEFAULT);
        assertThat(ProductCatalogSort.from("best_match")).isEqualTo(ProductCatalogSort.DEFAULT);
    }

    @Test
    @DisplayName("가격 정렬은 대소문자·공백에 관계없이 받는다")
    void from_price() {
        assertThat(ProductCatalogSort.from(" PRICE_ASC ")).isEqualTo(ProductCatalogSort.PRICE_ASC);
        assertThat(ProductCatalogSort.from("price_desc")).isEqualTo(ProductCatalogSort.PRICE_DESC);
    }

    @Test
    @DisplayName("모르는 정렬은 조용히 기본값으로 넘기지 않고 400으로 거절한다")
    void from_unknown() {
        assertThatThrownBy(() -> ProductCatalogSort.from("rating_desc"))
                .isInstanceOf(ProductException.class)
                .extracting(error -> ((ProductException) error).reason())
                .isEqualTo(ProductException.Reason.INVALID_PRODUCT_QUERY);
    }

    @Test
    @DisplayName("가격이 없는 상품의 정렬 키는 어느 방향이든 목록 끝을 가리킨다")
    void sortKeyOf_nullPrice() {
        assertThat(ProductCatalogSort.PRICE_ASC.sortKeyOf(null))
                .isEqualByComparingTo(ProductCatalogSort.NULL_PRICE_LAST_ASC);
        assertThat(ProductCatalogSort.PRICE_DESC.sortKeyOf(null))
                .isEqualByComparingTo(ProductCatalogSort.NULL_PRICE_LAST_DESC);
        assertThat(ProductCatalogSort.NULL_PRICE_LAST_ASC)
                .isGreaterThan(ProductCatalogSort.NULL_PRICE_LAST_DESC);
    }

    @Test
    @DisplayName("기본 정렬은 정렬 키가 없다 — 커서에는 ID만 담긴다")
    void sortKeyOf_default() {
        assertThat(ProductCatalogSort.DEFAULT.sortKeyOf(new BigDecimal("19.99"))).isNull();
        assertThat(ProductCatalogSort.PRICE_ASC.sortKeyOf(new BigDecimal("19.99")))
                .isEqualByComparingTo("19.99");
    }
}
