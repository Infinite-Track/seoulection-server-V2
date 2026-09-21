package com.seoulection.product.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ProductReviewJpaRepository extends JpaRepository<ProductReviewJpaEntity, Long> {
    List<ProductReviewJpaEntity> findAllByProductIdOrderByIdAsc(String productId);
}
