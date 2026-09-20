package com.seoulection.product.infrastructure.persistence.jpa;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface ProductEfficacyJpaRepository extends JpaRepository<ProductEfficacyJpaEntity, Integer> {
    // 효능마다 기여 성분을 따로 불러오지 않도록(N+1) 한 번에 가져온다.
    @EntityGraph(attributePaths = "contributingIngredients")
    List<ProductEfficacyJpaEntity> findAllByProductIdOrderByIdAsc(String productId);
}
