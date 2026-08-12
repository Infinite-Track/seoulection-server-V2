package com.seoulection.product.application.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.skin.domain.vo.CategoryScore;

import java.util.List;

/**
 * @param categories       사진 분석 특징 점수. 그대로 넘긴다.
 * @param surveyCategories 설문 자가진단으로 추정한 특징 점수. {@code categories}와 <b>미리 합치지 않는다</b> —
 *                         사진·설문 중 뭘 우선할지는 스코어링 정책이라 recommendation-server의
 *                         {@code merge_user_features}가 결정한다. api-server가 미리 합쳐버리면 정책이
 *                         바뀔 때마다 이 서비스도 같이 고쳐야 한다.
 * @param productCategory  추천 대상 상품 분류. {@code "all"}이면 카테고리를 가리지 않고 한 풀에서 뽑는다.
 *                         ⚠️ {@code categories}(피부 점수)와 이름이 비슷하지만 전혀 다른 것이다.
 * @param limit            이 요청 전체에서 받을 상품 개수(카테고리당 개수가 아니다).
 * @param photoWeight      같은 키가 사진·설문 둘 다에 있을 때 사진 쪽에 줄 가중치(0.0~1.0). 회원 경로는
 *                         {@code SkinReport.photoSharpness()}(있으면) 또는 {@code PhotoQualityPolicy}
 *                         기본값(없으면)에서 온다. 비회원 경로는 사진이 아예 없어 의미가 없다({@code null} 허용,
 *                         recommendation-server가 1.0으로 기본 처리).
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
        List<String> avoidances,
        @JsonProperty("survey_categories")
        List<CategoryScore> surveyCategories,
        @JsonProperty("photo_weight")
        Double photoWeight
) {
}
