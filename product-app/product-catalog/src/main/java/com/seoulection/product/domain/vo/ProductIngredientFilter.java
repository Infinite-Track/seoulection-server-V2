package com.seoulection.product.domain.vo;

import java.util.Set;

/**
 * 성분으로 상품을 거르는 조건. 이름은 전부 소문자 INCI 이름이고 상품 성분과 <b>완전 일치</b>로 비교한다.
 *
 * @param excludedInciNames 이 중 <b>하나라도</b> 든 상품은 뺀다.
 * @param requiredInciNames 이 성분이 <b>전부</b> 든 상품만 남긴다. "하나라도"가 아니다 — 성분을 더 고를수록
 *                          결과가 좁아져야 검색 조건으로서 자연스럽다.
 */
public record ProductIngredientFilter(Set<String> excludedInciNames, Set<String> requiredInciNames) {

    public static final ProductIngredientFilter NONE = new ProductIngredientFilter(Set.of(), Set.of());

    public ProductIngredientFilter {
        excludedInciNames = excludedInciNames == null ? Set.of() : Set.copyOf(excludedInciNames);
        requiredInciNames = requiredInciNames == null ? Set.of() : Set.copyOf(requiredInciNames);
    }

    public static ProductIngredientFilter excluding(Set<String> excludedInciNames) {
        return new ProductIngredientFilter(excludedInciNames, Set.of());
    }

    public boolean excludesIngredients() {
        return !excludedInciNames.isEmpty();
    }

    public boolean requiresIngredients() {
        return !requiredInciNames.isEmpty();
    }
}
