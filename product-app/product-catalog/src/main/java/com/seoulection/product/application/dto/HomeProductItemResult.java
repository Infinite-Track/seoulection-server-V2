package com.seoulection.product.application.dto;

/** 홈 상품 카드 — 카탈로그 요약에 "이 유저의 추천 이력에 있던 상품인지"를 덧붙인다. */
public record HomeProductItemResult(
        ProductCatalogItemResult product,
        boolean recommended
) {
}
