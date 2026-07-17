package com.seoulection.product.infrastructure.persistence.jpa;

import com.seoulection.product.domain.entity.ProductCatalog;
import com.seoulection.product.domain.entity.ProductCatalogSummary;
import com.seoulection.product.domain.repository.ProductCatalogRepository;
import com.seoulection.product.domain.vo.ProductCatalogCursor;
import com.seoulection.product.domain.vo.ProductCatalogSearchCondition;
import com.seoulection.product.domain.vo.ProductId;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class ProductCatalogRepositoryImpl implements ProductCatalogRepository {

    private final ProductCatalogJpaRepository productCatalogJpaRepository;

    @Override
    public Optional<ProductCatalog> findById(ProductId productId) {
        return productCatalogJpaRepository.findDetailById(productId.value())
                .map(ProductCatalogJpaEntity::toDetail);
    }

    @Override
    public List<ProductCatalogSummary> findSummariesByIds(Collection<String> productIds) {
        return productCatalogJpaRepository.findAllById(productIds)
                .stream()
                .map(ProductCatalogJpaEntity::toSummary)
                .toList();
    }

    @Override
    public List<ProductCatalogSummary> search(
            ProductCatalogSearchCondition condition,
            ProductCatalogCursor cursor,
            int limit
    ) {
        return productCatalogJpaRepository.search(
                condition.name(),
                condition.brand(),
                condition.category(),
                cursor == null ? "" : cursor.productId(),
                PageRequest.of(0, limit)
        ).stream()
                .map(ProductCatalogJpaEntity::toSummary)
                .toList();
    }
}
