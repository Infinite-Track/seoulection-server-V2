package com.seoulection.product.application.dto;

import com.seoulection.product.domain.vo.AvoidIngredientGroup;

/**
 * @param ingredientCount 그룹이 펼쳐지는 성분 이름 수
 * @param productCount    이 그룹을 고르면 목록에서 빠지는 상품 수
 */
public record AvoidIngredientGroupResult(
        String code,
        String label,
        String description,
        int ingredientCount,
        long productCount
) {

    public static AvoidIngredientGroupResult of(AvoidIngredientGroup group, long productCount) {
        return new AvoidIngredientGroupResult(
                group.name(),
                group.label(),
                group.description(),
                group.inciNames().size(),
                productCount
        );
    }
}
