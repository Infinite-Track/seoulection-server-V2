package com.seoulection.like.infrastructure.persistence.jpa;

import com.seoulection.like.domain.entity.ProductLike;
import com.seoulection.like.domain.vo.UserId;
import com.seoulection.product.domain.vo.ProductId;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** 상품 좋아요의 PostgreSQL 영속성 엔티티. */
@Entity
@Table(
        name = "product_like",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_product_like_user_product",
                columnNames = {"user_id", "product_id"}
        )
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class ProductLikeJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "product_id", nullable = false, length = 24)
    private String productId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    ProductLike toDomain() {
        return new ProductLike(
                new UserId(userId),
                new ProductId(productId),
                createdAt
        );
    }
}
