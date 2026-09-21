package com.seoulection.like.application.port.out;

import com.seoulection.like.domain.entity.ProductLike;
import com.seoulection.like.domain.vo.UserId;
import com.seoulection.like.domain.vo.ProductLikeCursor;
import com.seoulection.product.domain.vo.ProductId;

import java.util.List;

public interface ProductLikeRepository {

    /** 이미 같은 사용자-상품 좋아요가 있으면 변경하지 않는다. */
    boolean addIfAbsent(ProductLike productLike);

    /** 좋아요가 있으면 삭제하고, 이미 없으면 변경하지 않는다. */
    boolean delete(UserId userId, ProductId productId);

    boolean exists(UserId userId, ProductId productId);

    List<ProductLike> findHistory(
            UserId userId,
            ProductLikeCursor cursor,
            int limit
    );
}
