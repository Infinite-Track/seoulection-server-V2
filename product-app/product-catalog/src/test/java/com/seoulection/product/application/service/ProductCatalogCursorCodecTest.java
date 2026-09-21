package com.seoulection.product.application.service;

import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.product.domain.vo.ProductCatalogCursor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductCatalogCursorCodecTest {

    private final ProductCatalogCursorCodec codec = new ProductCatalogCursorCodec();

    @Test
    @DisplayName("상품 ID 커서를 손실 없이 인코딩하고 복원한다")
    void encodeAndDecode() {
        ProductCatalogCursor cursor = new ProductCatalogCursor("product-한글-1");

        assertThat(codec.decode(codec.encode(cursor))).isEqualTo(cursor);
    }

    @Test
    @DisplayName("가격 정렬 커서는 정렬 키까지 함께 실어 나른다")
    void encodeAndDecode_withSortKey() {
        ProductCatalogCursor cursor = new ProductCatalogCursor("product-1", new BigDecimal("19.99"));

        ProductCatalogCursor restored = codec.decode(codec.encode(cursor));

        assertThat(restored.productId()).isEqualTo("product-1");
        assertThat(restored.sortKey()).isEqualByComparingTo("19.99");
    }

    @Test
    @DisplayName("정렬 키가 없던 시절의 커서도 그대로 해석한다")
    void decode_legacyCursorWithoutSortKey() {
        String legacy = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("product-1".getBytes(StandardCharsets.UTF_8));

        assertThat(codec.decode(legacy)).isEqualTo(new ProductCatalogCursor("product-1", null));
    }

    @Test
    @DisplayName("조작되거나 깨진 상품 커서는 거부한다")
    void invalidCursor() {
        assertThatThrownBy(() -> codec.decode("%%%invalid%%%"))
                .isInstanceOf(ProductException.class)
                .extracting(error -> ((ProductException) error).reason())
                .isEqualTo(ProductException.Reason.INVALID_PRODUCT_QUERY);
    }
}
