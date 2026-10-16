package com.seoulection.like.adapter.out.persistence.jpa;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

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

    @Modifying
    @Query("delete from ProductLikeJpaEntity productLike where productLike.userId = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);

    boolean existsByUserIdAndProductId(Long userId, String productId);

    List<ProductLikeJpaEntity> findByUserIdOrderByCreatedAtDescProductIdDesc(
            Long userId,
            Pageable pageable
    );

    @Query("""
            select productLike
            from ProductLikeJpaEntity productLike
            where productLike.userId = :userId
              and (
                    productLike.createdAt < :cursorLikedAt
                    or (
                        productLike.createdAt = :cursorLikedAt
                        and productLike.productId < :cursorProductId
                    )
              )
            order by productLike.createdAt desc, productLike.productId desc
            """)
    List<ProductLikeJpaEntity> findHistoryAfter(
            @Param("userId") Long userId,
            @Param("cursorLikedAt") Instant cursorLikedAt,
            @Param("cursorProductId") String cursorProductId,
            Pageable pageable
    );
}
