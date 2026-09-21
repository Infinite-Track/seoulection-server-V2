package com.seoulection.product.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface YoutuberReviewJpaRepository extends JpaRepository<YoutuberReviewJpaEntity, Long> {
    List<YoutuberReviewJpaEntity> findAllByProductIdOrderByIdAsc(String productId);
}
