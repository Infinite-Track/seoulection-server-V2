package com.seoulection.product.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ReviewKeywordJpaRepository extends JpaRepository<ReviewKeywordJpaEntity, Long> {
    List<ReviewKeywordJpaEntity> findAllByProductIdOrderByMultipleDescKeywordAsc(String productId);
}
