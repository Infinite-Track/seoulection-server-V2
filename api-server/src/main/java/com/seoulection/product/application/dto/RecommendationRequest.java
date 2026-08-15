package com.seoulection.product.application.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.skin.domain.vo.CategoryScore;

import java.util.List;

/**
 * @param categories       사진 분석 특징 점수. 그대로 넘긴다.
 * @param productCategory  추천 대상 상품 분류. {@code "all"}이면 카테고리를 가리지 않고 한 풀에서 뽑는다.
 *                         ⚠️ {@code categories}(피부 점수)와 이름이 비슷하지만 전혀 다른 것이다.
 * @param limit            이 요청 전체에서 받을 상품 개수(카테고리당 개수가 아니다).
 */
public record RecommendationRequest(
        @JsonProperty("user_id")
        Long userId,
        @JsonProperty("skin_report_id")
        Long skinReportId,
        @JsonProperty("skin_type_code")
        String skinTypeCode,
        List<CategoryScore> categories,
        Integer limit,
        String algorithm,
        @JsonProperty("product_category")
        String productCategory,
        List<String> avoidances
) {
}
