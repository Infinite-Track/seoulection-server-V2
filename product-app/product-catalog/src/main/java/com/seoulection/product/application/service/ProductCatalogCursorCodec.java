package com.seoulection.product.application.service;

import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.product.domain.vo.ProductCatalogCursor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

@Component
public class ProductCatalogCursorCodec {

    /**
     * 정렬 키와 productId를 가르는 구분자. 정렬 키가 십진수라 이 문자를 포함할 수 없고,
     * 해석할 때 첫 번째 것만 자르므로 productId 안에 같은 문자가 있어도 안전하다.
     */
    private static final String SEPARATOR = "|";

    public String encode(ProductCatalogCursor cursor) {
        // 정렬 키가 없는 커서(기본 정렬)는 예전과 똑같이 productId만 담는다 — 이미 나가 있는 커서와 호환된다.
        String raw = cursor.sortKey() == null
                ? cursor.productId()
                : cursor.sortKey().toPlainString() + SEPARATOR + cursor.productId();
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    public ProductCatalogCursor decode(String encodedCursor) {
        if (encodedCursor == null || encodedCursor.isBlank()) {
            return null;
        }

        try {
            String raw = new String(
                    Base64.getUrlDecoder().decode(encodedCursor),
                    StandardCharsets.UTF_8
            );
            int separatorIndex = raw.indexOf(SEPARATOR);
            if (separatorIndex < 0) {
                return new ProductCatalogCursor(requireProductId(raw), null);
            }
            BigDecimal sortKey = new BigDecimal(raw.substring(0, separatorIndex));
            return new ProductCatalogCursor(
                    requireProductId(raw.substring(separatorIndex + SEPARATOR.length())),
                    sortKey
            );
        } catch (IllegalArgumentException e) {
            throw new ProductException(
                    ProductException.Reason.INVALID_PRODUCT_QUERY,
                    "상품 목록 커서 해석 실패 cursor=" + encodedCursor,
                    e
            );
        }
    }

    private String requireProductId(String productId) {
        if (productId.isBlank()) {
            throw new IllegalArgumentException("상품 커서의 productId가 비어 있음");
        }
        return productId;
    }
}
