package com.seoulection.like.infrastructure.persistence.jpa;

import com.seoulection.TestcontainersConfiguration;
import com.seoulection.like.domain.entity.ProductLike;
import com.seoulection.like.domain.repository.ProductLikeRepository;
import com.seoulection.like.domain.vo.UserId;
import com.seoulection.product.domain.vo.ProductId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class ProductLikeRepositoryTest {

    @Autowired
    ProductLikeRepository repository;

    @Test
    @DisplayName("동일한 사용자-상품 좋아요는 한 건만 저장된다")
    void add_isIdempotent() {
        UserId userId = new UserId(101L);
        ProductId productId = new ProductId("6a4a584cd24e9523af8cda63");

        assertThat(repository.addIfAbsent(ProductLike.create(userId, productId))).isTrue();
        assertThat(repository.addIfAbsent(ProductLike.create(userId, productId))).isFalse();
        assertThat(repository.exists(userId, productId)).isTrue();
    }

    @Test
    @DisplayName("좋아요 삭제는 실제 행을 제거하고 반복 요청에도 안전하다")
    void delete_isIdempotent() {
        UserId userId = new UserId(102L);
        ProductId productId = new ProductId("6a4a584cd24e9523af8cda16");
        repository.addIfAbsent(ProductLike.create(userId, productId));

        assertThat(repository.delete(userId, productId)).isTrue();
        assertThat(repository.exists(userId, productId)).isFalse();
        assertThat(repository.delete(userId, productId)).isFalse();
    }
}
