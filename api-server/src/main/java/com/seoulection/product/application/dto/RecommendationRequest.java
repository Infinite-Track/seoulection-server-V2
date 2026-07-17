package com.seoulection.product.application.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.skin.domain.vo.CategoryScore;

import java.util.List;
import java.util.UUID;

public record RecommendationRequest(
        @JsonProperty("batch_id")
        UUID batchId,
        @JsonProperty("user_id")
        Long userId,
        @JsonProperty("skin_report_id")
        Long skinReportId,
        @JsonProperty("skin_type_code")
        String skinTypeCode,
        List<CategoryScore> categories,
        Integer limit
) {
}
