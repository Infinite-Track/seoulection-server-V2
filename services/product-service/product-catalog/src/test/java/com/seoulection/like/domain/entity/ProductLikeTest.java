package com.seoulection.like.domain.entity;

import com.seoulection.like.domain.vo.UserId;
import com.seoulection.product.domain.vo.ProductId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ProductLikeTest {

    @Test
    @DisplayName("사용자와 상품으로 좋아요를 생성한다")
    void create() {
        ProductLike productLike = ProductLike.create(
                new UserId(1L),
                new ProductId("6a4a584cd24e9523af8cda63")
        );

        assertThat(productLike.userId().value()).isEqualTo(1L);
        assertThat(productLike.productId().value()).isEqualTo("6a4a584cd24e9523af8cda63");
        assertThat(productLike.createdAt()).isNotNull();
    }
}
