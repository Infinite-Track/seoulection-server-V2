package com.seoulection.product.infrastructure.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ProductIngredientJpaRepository extends JpaRepository<ProductIngredientJpaEntity, Long> {
    List<ProductIngredientJpaEntity> findAllByProductIdOrderByInciOrderAscIdAsc(String productId);
}
