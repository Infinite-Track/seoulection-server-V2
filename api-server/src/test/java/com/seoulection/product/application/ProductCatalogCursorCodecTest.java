package com.seoulection.product.application;

import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.product.domain.vo.ProductCatalogCursor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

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
    @DisplayName("조작되거나 깨진 상품 커서는 거부한다")
    void invalidCursor() {
        assertThatThrownBy(() -> codec.decode("%%%invalid%%%"))
                .isInstanceOf(ProductException.class)
                .extracting(error -> ((ProductException) error).reason())
                .isEqualTo(ProductException.Reason.INVALID_PRODUCT_QUERY);
    }
}
