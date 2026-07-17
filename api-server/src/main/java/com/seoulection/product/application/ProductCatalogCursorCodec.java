package com.seoulection.product.application;

import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.product.domain.vo.ProductCatalogCursor;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

@Component
public class ProductCatalogCursorCodec {

    public String encode(ProductCatalogCursor cursor) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(cursor.productId().getBytes(StandardCharsets.UTF_8));
    }

    public ProductCatalogCursor decode(String encodedCursor) {
        if (encodedCursor == null || encodedCursor.isBlank()) {
            return null;
        }

        try {
            String productId = new String(
                    Base64.getUrlDecoder().decode(encodedCursor),
                    StandardCharsets.UTF_8
            );
            if (productId.isBlank()) {
                throw new IllegalArgumentException("상품 커서의 productId가 비어 있음");
            }
            return new ProductCatalogCursor(productId);
        } catch (IllegalArgumentException e) {
            throw new ProductException(
                    ProductException.Reason.INVALID_PRODUCT_QUERY,
                    "상품 목록 커서 해석 실패 cursor=" + encodedCursor,
                    e
            );
        }
    }
}
