package com.seoulection.product.adapter.out.persistence.jpa;

import com.seoulection.product.domain.entity.ProductCatalog;
import com.seoulection.product.domain.entity.ProductCatalogSummary;
import com.seoulection.product.application.port.out.ProductCatalogRepository;
import com.seoulection.product.domain.vo.ProductCatalogCursor;
import com.seoulection.product.domain.vo.ProductCatalogSearchCondition;
import com.seoulection.product.domain.vo.ProductCatalogSort;
import com.seoulection.product.domain.vo.ProductId;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class ProductCatalogRepositoryImpl implements ProductCatalogRepository {

    private final ProductCatalogJpaRepository productCatalogJpaRepository;
    private final EntityManager entityManager;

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
    public List<ProductCatalogSummary> findTrending(int limit) {
        return toSummaries(productCatalogJpaRepository.findTrending(limit));
    }

    @Override
    public List<ProductCatalogSummary> findCleanAndSafe(int limit) {
        return toSummaries(productCatalogJpaRepository.findCleanAndSafe(limit));
    }

    @Override
    public List<ProductCatalogSummary> findNewest(int limit) {
        return toSummaries(productCatalogJpaRepository.findNewest(limit));
    }

    @Override
    public List<ProductCatalogSummary> findLatestSunscreens(int limit) {
        return toSummaries(productCatalogJpaRepository.findLatestSunscreens(limit));
    }

    @Override
    public List<ProductCatalogSummary> search(
            ProductCatalogSearchCondition condition,
            ProductCatalogSort sort,
            ProductCatalogCursor cursor,
            int limit
    ) {
        // 켜진 조건만 넣은 SQL 을 만든다 — 왜 고정 쿼리가 아닌지는 ProductCatalogSearchSql 에 적었다.
        ProductCatalogSearchSql search = ProductCatalogSearchSql.of(condition, sort, cursor, limit);
        Query query = entityManager.createNativeQuery(search.sql(), ProductCatalogJpaEntity.class);
        search.parameters().forEach(query::setParameter);
        @SuppressWarnings("unchecked")
        List<ProductCatalogJpaEntity> products = query.getResultList();
        return toSummaries(products);
    }

    private List<ProductCatalogSummary> toSummaries(
            List<ProductCatalogJpaEntity> products
    ) {
        return products.stream()
                .map(ProductCatalogJpaEntity::toSummary)
                .toList();
    }
}
