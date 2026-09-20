package com.seoulection.product.domain.entity;

import java.util.List;

/** 상품 상세에 필요한 성분 분석과 효능을 하나의 조회 결과로 묶는다. */
public final class ProductAnalysis {

    private final ProductInciIngredients ingredients;
    private final List<ProductEfficacyEffect> effects;

    public ProductAnalysis(ProductInciIngredients ingredients, List<ProductEfficacyEffect> effects) {
        this.ingredients = ingredients == null
                ? new ProductInciIngredients(List.of(), List.of())
                : ingredients;
        this.effects = effects == null ? List.of() : List.copyOf(effects);
    }

    public ProductInciIngredients ingredients() {
        return ingredients;
    }

    public List<ProductEfficacyEffect> effects() {
        return effects;
    }

    public boolean isEmpty() {
        return ingredients.declared().isEmpty() && effects.isEmpty();
    }
}
