package com.seoulection.product.domain.vo;

import com.seoulection.product.domain.exception.ProductException;

public record ProductId(String value) {

    public ProductId {
        if (value == null || value.isBlank()) {
            throw new ProductException(
                    ProductException.Reason.INVALID_PRODUCT_ID,
                    "상품 ID가 비어 있습니다."
            );
        }
    }
}
