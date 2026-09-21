package com.seoulection.product.infrastructure.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface YoutuberReviewJpaRepository extends JpaRepository<YoutuberReviewJpaEntity, Long> {
    List<YoutuberReviewJpaEntity> findAllByProductIdOrderByIdAsc(String productId);
}
