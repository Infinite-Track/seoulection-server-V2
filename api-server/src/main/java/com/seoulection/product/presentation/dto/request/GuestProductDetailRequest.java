package com.seoulection.product.presentation.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.product.application.dto.FeatureContributionResult;
import com.seoulection.skin.domain.vo.CategoryScore;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * 비회원 큐레이션 상세 요청 본문. 비회원 추천은 배치를 저장하지 않으므로(guest-recommend 참고),
 * 상세 화면에 필요한 매칭 정보를 그 응답에서 이미 받은 그대로 클라이언트가 다시 실어 보낸다 —
 * 서버는 이 요청 안의 값만으로 계산하고, 상품/성분 같은 공개 데이터 조회 외에는 아무것도 조회·저장하지 않는다.
 */
public record GuestProductDetailRequest(
        @NotBlank
        @JsonProperty("product_id")
        String productId,
        @NotNull
        @JsonProperty("matched_features")
        List<String> matchedFeatures,
        @NotNull
        @JsonProperty("feature_contributions")
        List<FeatureContributionResult> featureContributions,
        @NotNull
        @JsonProperty("survey_categories")
        List<CategoryScore> surveyCategories,
        @JsonProperty("final_score")
        Double finalScore
) {
}
