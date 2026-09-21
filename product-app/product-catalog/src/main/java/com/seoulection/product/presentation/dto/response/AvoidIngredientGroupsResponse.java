package com.seoulection.product.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.product.application.dto.AvoidIngredientGroupResult;

import java.util.List;

public record AvoidIngredientGroupsResponse(List<Group> groups) {

    public record Group(
            String code,
            String label,
            String description,
            @JsonProperty("ingredient_count") int ingredientCount,
            @JsonProperty("product_count") long productCount
    ) {
    }

    public static AvoidIngredientGroupsResponse from(List<AvoidIngredientGroupResult> groups) {
        return new AvoidIngredientGroupsResponse(groups.stream()
                .map(group -> new Group(
                        group.code(),
                        group.label(),
                        group.description(),
                        group.ingredientCount(),
                        group.productCount()
                ))
                .toList());
    }
}
