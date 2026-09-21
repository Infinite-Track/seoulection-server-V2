package com.seoulection.like.adapter.out.persistence.jpa;

import com.seoulection.TestcontainersConfiguration;
import com.seoulection.like.domain.entity.ProductLike;
import com.seoulection.like.application.port.out.ProductLikeRepository;
import com.seoulection.like.domain.vo.UserId;
import com.seoulection.like.domain.vo.ProductLikeCursor;
import com.seoulection.product.domain.vo.ProductId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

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

    @Test
    @DisplayName("사용자의 좋아요 이력을 커서 기준 최신순으로 조회한다")
    void findHistory() {
        UserId userId = new UserId(103L);
        ProductLike newest = like(userId, "70711f25766cca221fe02fbe", "2026-07-19T10:00:00Z");
        ProductLike middle = like(userId, "3fe5df13f8d689ad3d91cd90", "2026-07-19T09:00:00Z");
        ProductLike oldest = like(userId, "9348ea921e7e265639c35fab", "2026-07-19T08:00:00Z");
        repository.addIfAbsent(oldest);
        repository.addIfAbsent(newest);
        repository.addIfAbsent(middle);
        repository.addIfAbsent(like(
                new UserId(104L),
                "a4638c1687242c06aaa1d27f",
                "2026-07-19T11:00:00Z"
        ));

        List<ProductLike> firstPage = repository.findHistory(userId, null, 2);
        List<ProductLike> secondPage = repository.findHistory(
                userId,
                new ProductLikeCursor(middle.createdAt(), middle.productId().value()),
                2
        );

        assertThat(firstPage).extracting(like -> like.productId().value())
                .containsExactly(newest.productId().value(), middle.productId().value());
        assertThat(secondPage).extracting(like -> like.productId().value())
                .containsExactly(oldest.productId().value());
    }

    private ProductLike like(UserId userId, String productId, String createdAt) {
        return new ProductLike(
                userId,
                new ProductId(productId),
                Instant.parse(createdAt)
        );
    }
}
