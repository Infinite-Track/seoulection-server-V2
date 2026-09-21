package com.seoulection.product.domain.vo;

import java.util.Set;

/**
 * @param ingredientFilter 성분 조건. 기피 성분이 걸려 있을 때는 성분 데이터가 없는 상품도 빠진다 —
 *                         성분을 모르는 상품을 "기피 성분이 없다"고 보장할 수 없다.
 * @param priceRange       가격 범위. 걸려 있으면 가격이 없는 상품은 빠진다.
 */
public record ProductCatalogSearchCondition(
        String name,
        String brand,
        String category,
        ProductIngredientFilter ingredientFilter,
        ProductPriceRange priceRange
) {

    public ProductCatalogSearchCondition {
        ingredientFilter = ingredientFilter == null ? ProductIngredientFilter.NONE : ingredientFilter;
        priceRange = priceRange == null ? ProductPriceRange.NONE : priceRange;
    }

    public ProductCatalogSearchCondition(String name, String brand, String category, ProductIngredientFilter ingredientFilter) {
        this(name, brand, category, ingredientFilter, ProductPriceRange.NONE);
    }

    public ProductCatalogSearchCondition(String name, String brand, String category) {
        this(name, brand, category, ProductIngredientFilter.NONE);
    }

    public ProductCatalogSearchCondition(String name, String brand, String category, Set<String> excludedInciNames) {
        this(name, brand, category, ProductIngredientFilter.excluding(excludedInciNames));
    }
}
