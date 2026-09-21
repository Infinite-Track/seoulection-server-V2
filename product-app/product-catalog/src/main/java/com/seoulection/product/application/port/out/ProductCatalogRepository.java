package com.seoulection.product.application.port.out;

import com.seoulection.product.domain.entity.ProductCatalog;
import com.seoulection.product.domain.entity.ProductCatalogSummary;
import com.seoulection.product.domain.vo.ProductCatalogCursor;
import com.seoulection.product.domain.vo.ProductCatalogSearchCondition;
import com.seoulection.product.domain.vo.ProductCatalogSort;
import com.seoulection.product.domain.vo.ProductId;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductCatalogRepository {

    Optional<ProductCatalog> findById(ProductId productId);

    List<ProductCatalogSummary> findSummariesByIds(Collection<String> productIds);

    List<ProductCatalogSummary> findTrending(int limit);

    List<ProductCatalogSummary> findCleanAndSafe(int limit);

    List<ProductCatalogSummary> findNewest(int limit);

    List<ProductCatalogSummary> findLatestSunscreens(int limit);

    List<ProductCatalogSummary> search(
            ProductCatalogSearchCondition condition,
            ProductCatalogSort sort,
            ProductCatalogCursor cursor,
            int limit
    );
}
