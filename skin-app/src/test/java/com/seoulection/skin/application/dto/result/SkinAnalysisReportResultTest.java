package com.seoulection.skin.application.dto.result;

import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.vo.CategoryScore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SkinAnalysisReportResultTest {

    private static SkinReport report(String skinTypeCode) {
        return new SkinReport(5L, 1L, null, "model", "skin v2", skinTypeCode,
                List.of(new CategoryScore("pores_score", 0.3)), Instant.parse("2026-10-20T00:00:00Z"), null);
    }

    @Test
    @DisplayName("표기(label)와 피부 타입 이름은 저장하지 않고 응답을 만들 때 enum 에서 붙인다")
    void labelsComeFromEnum() {
        var combined = List.of(new CategoryScore("pores_score", 0.3, "bad"), new CategoryScore("water_score", 0.6, "okay"));

        var result = SkinAnalysisReportResult.from(report("combination"), combined);

        assertThat(result.skinType()).isEqualTo("Combination");
        assertThat(result.skinTypeCode()).isEqualTo("combination");
        assertThat(result.categories()).containsExactly(
                new SkinCategoryResult("pores_score", "Pores", 0.3, "bad"),
                new SkinCategoryResult("water_score", "Hydration", 0.6, "okay"));
        assertThat(result.topConcerns()).containsExactly("pores_score", "water_score");
        assertThat(result.trustedCategoryKeys()).as("사진에서 온 지표만 — 수분은 설문").containsExactly("pores_score");
    }

    @Test
    @DisplayName("AILabTools 리포트라도 CORE(수분 등)는 사진 지표로 치지 않는다. 모르는 분석기면 사진 지표가 없다")
    void trustedKeysFollowProvider() {
        var categories = List.of(new CategoryScore("water_score", 0.5), new CategoryScore("acne_score", 0.4));
        var ailab = new SkinReport(6L, 1L, "raw", "ailabtools", null, "dry", categories, Instant.now(), null);
        var unknown = new SkinReport(7L, 1L, "raw", "someone", null, "dry", categories, Instant.now(), null);

        assertThat(SkinAnalysisReportResult.from(ailab, categories).trustedCategoryKeys()).containsExactly("acne_score");
        assertThat(SkinAnalysisReportResult.from(unknown, categories).trustedCategoryKeys()).isEmpty();
    }

    @Test
    @DisplayName("피부 타입을 모르면(설문 무응답·모름) 둘 다 null")
    void unknownSkinTypeIsNull() {
        var result = SkinAnalysisReportResult.from(report(null), List.of());

        assertThat(result.skinType()).isNull();
        assertThat(result.skinTypeCode()).isNull();
        assertThat(result.topConcerns()).isEmpty();
    }

    @Test
    @DisplayName("사진 리포트는 source=PHOTO, 설문만 리포트는 source=SURVEY 이고 사진 지표가 없어 고민은 설문 점수에서 뽑는다")
    void sourceFollowsReport() {
        var combined = List.of(new CategoryScore("water_score", 0.2, "bad"), new CategoryScore("acne_score", 0.8, "good"));
        var survey = SkinReport.surveyOnly(1L, "dry", Instant.parse("2026-10-27T00:00:00Z"));

        var surveyResult = SkinAnalysisReportResult.from(survey, combined);

        assertThat(SkinAnalysisReportResult.from(report("dry"), combined).source()).isEqualTo("PHOTO");
        assertThat(surveyResult.source()).isEqualTo("SURVEY");
        assertThat(surveyResult.skinTypeCode()).isEqualTo("dry");
        assertThat(surveyResult.trustedCategoryKeys()).as("분석기가 없으니 사진 지표도 없다").isEmpty();
        assertThat(surveyResult.topConcerns()).containsExactly("water_score", "acne_score");
    }
}
