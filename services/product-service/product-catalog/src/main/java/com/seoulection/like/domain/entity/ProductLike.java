package com.seoulection.like.domain.entity;

import com.seoulection.like.domain.exception.ProductLikeException;
import com.seoulection.like.domain.vo.UserId;
import com.seoulection.product.domain.vo.ProductId;

import java.time.Instant;

public record ProductLike(
        UserId userId,
        ProductId productId,
        Instant createdAt
) {
    public ProductLike {
        if (userId == null) {
            throw new ProductLikeException(
                    ProductLikeException.Reason.INVALID_USER_ID,
                    "ProductLike 생성 시 userId가 null입니다."
            );
        }

        if (productId == null) {
            throw new ProductLikeException(
                    ProductLikeException.Reason.INVALID_PRODUCT_ID,
                    "ProductLike 생성 시 productId가 null입니다."
            );
        }

        if (createdAt == null) {
            throw new ProductLikeException(
                    ProductLikeException.Reason.INVALID_CREATED_AT,
                    "ProductLike 생성 시 createdAt이 null입니다."
            );
        }
    }

    public static ProductLike create(
            UserId userId,
            ProductId productId
    ) {
        return new ProductLike(
                userId,
                productId,
                Instant.now()
        );
    }
}
