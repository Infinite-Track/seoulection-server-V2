package com.seoulection.like.domain.vo;

import com.seoulection.like.domain.exception.ProductLikeException;

public record UserId(Long value) {

    public UserId {
        if (value == null || value <= 0) {
            throw new ProductLikeException(
                    ProductLikeException.Reason.INVALID_USER_ID,
                    "상품 좋아요 userId가 올바르지 않습니다: " + value
            );
        }
    }
}
