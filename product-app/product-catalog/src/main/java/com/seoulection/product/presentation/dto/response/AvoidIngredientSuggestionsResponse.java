package com.seoulection.product.presentation.dto.response;

import java.util.List;

/** 소문자 INCI 이름. 고른 값을 {@code avoidIngredients}로 그대로 되돌려 보내면 필터에서 완전 일치한다. */
public record AvoidIngredientSuggestionsResponse(List<String> ingredients) {
}
