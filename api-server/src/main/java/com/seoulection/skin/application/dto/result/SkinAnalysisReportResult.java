package com.seoulection.skin.application.dto.result;

import com.seoulection.skin.domain.vo.CategoryScore;

import java.time.Instant;
import java.util.List;

public record SkinAnalysisReportResult(
        Long skinReportId,
        String skinType,
        String skinTypeCode,
        List<CategoryScore> categories,
        List<String> topConcerns,
        Instant analyzedAt
) {
    public static SkinAnalysisReportResult of(Long skinReportId, SkinCategoryReport report) {
        return new SkinAnalysisReportResult(
                skinReportId,
                report.skinType(),
                report.skinTypeCode(),
                report.categories(),
                report.topConcerns(),
                report.analyzedAt()
        );
    }
}
