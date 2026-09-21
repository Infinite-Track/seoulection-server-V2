package com.seoulection.product.adapter.out.persistence.jpa;

import com.seoulection.product.domain.entity.ProductCatalog;
import com.seoulection.product.domain.entity.ProductCatalogSummary;
import com.seoulection.product.application.port.out.ProductCatalogRepository;
import com.seoulection.product.domain.vo.ProductCatalogCursor;
import com.seoulection.product.domain.vo.ProductCatalogSearchCondition;
import com.seoulection.product.domain.vo.ProductCatalogSort;
import com.seoulection.product.domain.vo.ProductIngredientFilter;
import com.seoulection.product.domain.vo.ProductId;
import com.seoulection.product.domain.vo.ProductPriceRange;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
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
        // 가격 정렬인데 정렬 키가 없는 커서(=다른 정렬에서 받아온 커서)는 이어 읽을 위치를 모른다.
        // 첫 페이지로 되돌린다 — 엉뚱한 위치에서 이어 읽어 상품이 통째로 빠지는 것보다 낫다.
        ProductCatalogCursor effective =
                sort.isByPrice() && cursor != null && cursor.sortKey() == null ? null : cursor;
        String cursorProductId = effective == null ? "" : effective.productId();
        // 커서가 없어도 바인딩할 값은 있어야 한다. 쿼리에서 :cursorProductId = '' 가 먼저 통과시키므로 쓰이지 않는다.
        BigDecimal cursorSortKey = effective == null ? BigDecimal.ZERO : effective.sortKey();

        // 필터가 꺼져 있어도 in 절에는 값이 하나는 있어야 한다. 빈 문자열은 어떤 성분 이름과도 일치하지 않는다.
        ProductIngredientFilter filter = condition.ingredientFilter();
        Collection<String> excludedInciNames =
                filter.excludesIngredients() ? filter.excludedInciNames() : List.of("");
        Collection<String> requiredInciNames =
                filter.requiresIngredients() ? filter.requiredInciNames() : List.of("");
        // 가격 조건이 없어도 바인딩할 값은 있어야 한다(null 숫자는 네이티브 쿼리에서 타입을 못 정한다).
        // 플래그가 false 면 쿼리가 먼저 통과시키므로 이 자리 채움 값은 쓰이지 않는다.
        ProductPriceRange price = condition.priceRange();
        BigDecimal minPrice = price.hasMin() ? price.minPrice() : BigDecimal.ZERO;
        BigDecimal maxPrice = price.hasMax() ? price.maxPrice() : BigDecimal.ZERO;
        return toSummaries(switch (sort) {
            case DEFAULT -> productCatalogJpaRepository.search(
                    condition.name(),
                    condition.brand(),
                    condition.category(),
                    filter.excludesIngredients(),
                    excludedInciNames,
                    filter.requiresIngredients(),
                    requiredInciNames,
                    filter.requiredInciNames().size(),
                    price.hasMin(),
                    minPrice,
                    price.hasMax(),
                    maxPrice,
                    cursorProductId,
                    PageRequest.of(0, limit)
            );
            case PRICE_ASC -> productCatalogJpaRepository.searchOrderByPriceAsc(
                    condition.name(),
                    condition.brand(),
                    condition.category(),
                    filter.excludesIngredients(),
                    excludedInciNames,
                    filter.requiresIngredients(),
                    requiredInciNames,
                    filter.requiredInciNames().size(),
                    price.hasMin(),
                    minPrice,
                    price.hasMax(),
                    maxPrice,
                    cursorSortKey,
                    cursorProductId,
                    ProductCatalogSort.NULL_PRICE_LAST_ASC,
                    limit
            );
            case PRICE_DESC -> productCatalogJpaRepository.searchOrderByPriceDesc(
                    condition.name(),
                    condition.brand(),
                    condition.category(),
                    filter.excludesIngredients(),
                    excludedInciNames,
                    filter.requiresIngredients(),
                    requiredInciNames,
                    filter.requiredInciNames().size(),
                    price.hasMin(),
                    minPrice,
                    price.hasMax(),
                    maxPrice,
                    cursorSortKey,
                    cursorProductId,
                    ProductCatalogSort.NULL_PRICE_LAST_DESC,
                    limit
            );
        });
    }

    private List<ProductCatalogSummary> toSummaries(
            List<ProductCatalogJpaEntity> products
    ) {
        return products.stream()
                .map(ProductCatalogJpaEntity::toSummary)
                .toList();
    }
}
