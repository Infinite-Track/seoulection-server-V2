package com.seoulection.skin.application.dto.result;

import com.seoulection.skin.domain.entity.SkinReport;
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

    public static SkinAnalysisReportResult of(Long skinReportId, SkinCategoryReport report,
                                              List<CategoryScore> categories) {
        return new SkinAnalysisReportResult(skinReportId, report.skinType(), report.skinTypeCode(),
                categories, report.topConcerns(), report.analyzedAt());
    }

    /**
     * 저장된 리포트를 그대로 옮긴다(조회 경로). 분석 직후 응답과 <b>같은 형태</b>여야 한다 —
     * 프론트가 "방금 분석한 결과"와 "저장된 내 프로필"을 같은 파서로 다룰 수 있게.
     */
    public static SkinAnalysisReportResult from(SkinReport report) {
        return new SkinAnalysisReportResult(
                report.id(),
                report.skinType(),
                report.skinTypeCode(),
                report.categories(),
                report.topConcerns(),
                report.analyzedAt()
        );
    }

    public static SkinAnalysisReportResult from(SkinReport report, List<CategoryScore> categories) {
        return new SkinAnalysisReportResult(report.id(), report.skinType(), report.skinTypeCode(), categories,
                report.topConcerns(), report.analyzedAt());
    }
}
