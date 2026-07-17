package com.seoulection.like.infrastructure.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

interface ProductLikeJpaRepository extends JpaRepository<ProductLikeJpaEntity, Long> {

    @Modifying
    @Query(value = """
            INSERT INTO product_like (user_id, product_id, created_at)
            VALUES (:userId, :productId, :createdAt)
            ON CONFLICT (user_id, product_id) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("userId") Long userId,
            @Param("productId") String productId,
            @Param("createdAt") Instant createdAt
    );

    @Modifying
    @Query("""
            delete from ProductLikeJpaEntity productLike
            where productLike.userId = :userId
              and productLike.productId = :productId
            """)
    int deleteByUserIdAndProductId(
            @Param("userId") Long userId,
            @Param("productId") String productId
    );

    boolean existsByUserIdAndProductId(Long userId, String productId);
}
