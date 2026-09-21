package com.seoulection.product.application.port.out;

import java.util.Collection;
import java.util.List;

/** 기피 성분 선택 화면이 쓰는 상품 성분 조회. 이름은 전부 소문자 INCI 이름이다. */
public interface AvoidIngredientRepository {

    /** 이름에 {@code query}가 <b>부분 일치</b>하는 성분. 자동완성 후보라 부분 일치고, 필터 자체는 완전 일치다. */
    List<String> suggestInciNames(String query, int limit);

    /** {@code inciNames} 중 하나라도 든 상품 수. */
    long countProductsContainingAny(Collection<String> inciNames);

    /** 상품에 실제로 쓰인 성분 이름 전체(중복 없음). */
    List<String> findDistinctInciNames();
}
