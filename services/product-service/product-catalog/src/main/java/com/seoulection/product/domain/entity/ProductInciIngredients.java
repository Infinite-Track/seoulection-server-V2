package com.seoulection.product.domain.entity;

import java.util.List;

public record ProductInciIngredients(
        List<String> declared,
        List<ProductIngredientAnalysis> parsed
) {
    public ProductInciIngredients {
        declared = declared == null ? List.of() : List.copyOf(declared);
        parsed = parsed == null ? List.of() : List.copyOf(parsed);
    }
}
