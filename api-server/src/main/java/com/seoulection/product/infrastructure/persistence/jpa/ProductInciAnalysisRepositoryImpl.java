package com.seoulection.product.infrastructure.persistence.jpa;

import com.seoulection.product.domain.entity.ProductInciAnalysis;
import com.seoulection.product.domain.repository.ProductInciAnalysisRepository;
import com.seoulection.product.domain.vo.ProductId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class ProductInciAnalysisRepositoryImpl implements ProductInciAnalysisRepository {

    private final ProductInciAnalysisJpaRepository repository;

    @Override
    public Optional<ProductInciAnalysis> findByProductId(ProductId productId) {
        return repository.findById(productId.value())
                .map(ProductInciAnalysisJpaEntity::toDomain);
    }
}
