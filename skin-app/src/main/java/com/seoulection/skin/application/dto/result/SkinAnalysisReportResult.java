package com.seoulection.skin.application.dto.result;

import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.vo.CategoryScore;
import com.seoulection.skin.domain.vo.ModelAnalysisResult;

import java.time.Instant;
import java.util.List;

public record SkinAnalysisReportResult(
        Long skinReportId,
        String skinType,
        String skinTypeCode,
        List<CategoryScore> categories,
        List<String> topConcerns,
        Instant analyzedAt,
        /** 자체 모델 워커 결과(비동기 경로). 아직 안 왔거나 동기 경로면 null — 프론트는 없는 것으로 다룬다. */
        ModelAnalysisResult modelResult
) {
    public static SkinAnalysisReportResult of(Long skinReportId, SkinCategoryReport report) {
        return new SkinAnalysisReportResult(
                skinReportId,
                report.skinType(),
                report.skinTypeCode(),
                report.categories(),
                report.topConcerns(),
                report.analyzedAt(),
                null
        );
    }

    public static SkinAnalysisReportResult of(Long skinReportId, SkinCategoryReport report,
                                              List<CategoryScore> categories) {
        return new SkinAnalysisReportResult(skinReportId, report.skinType(), report.skinTypeCode(),
                categories, report.topConcerns(), report.analyzedAt(), null);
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
                report.analyzedAt(),
                report.modelResult()
        );
    }

    public static SkinAnalysisReportResult from(SkinReport report, List<CategoryScore> categories) {
        return new SkinAnalysisReportResult(report.id(), report.skinType(), report.skinTypeCode(), categories,
                report.topConcerns(), report.analyzedAt(), report.modelResult());
    }
}
