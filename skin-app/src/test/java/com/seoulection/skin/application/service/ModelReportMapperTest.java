package com.seoulection.skin.application.service;

import com.seoulection.contract.skin.AnalysisCompletedV1;
import com.seoulection.skin.domain.vo.CategoryScore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class ModelReportMapperTest {

    private final ModelReportMapper mapper = new ModelReportMapper();

    @Test
    @DisplayName("★ 볼 모공 등급 → pores, 이마·미간·눈가 주름 평균 → wrinkle, 이마·볼 색소 평균 → melanin. 세 지표만")
    void mapsRegionGradesToThreeCategories() {
        var categories = mapper.toCategories(event(
                new AnalysisCompletedV1.AnalysisCompletedV1MetricsForehead("2", "1"),
                new AnalysisCompletedV1.AnalysisCompletedV1MetricsGlabella("1"),
                new AnalysisCompletedV1.AnalysisCompletedV1MetricsEyes("2", 23.6),
                new AnalysisCompletedV1.AnalysisCompletedV1MetricsCheeks(1325.0, "3", "1")));

        assertThat(categories).extracting(CategoryScore::key)
                .containsExactly("pores_score", "wrinkle_score", "melanin_score");
        assertThat(scoreOf(categories, "pores_score")).isCloseTo(1.0 - 2.0 / 3, within(1e-9));   // "3" → 인덱스 2 / 3
        assertThat(scoreOf(categories, "wrinkle_score")).isCloseTo(1.0 - (2 + 1 + 2) / 3.0 / 6, within(1e-9));
        assertThat(scoreOf(categories, "melanin_score")).isCloseTo(1.0 - 1.0 / 4, within(1e-9));
        assertThat(categories).allSatisfy(c -> assertThat(c.level()).isNull());
    }

    @Test
    @DisplayName("모르는 등급 문자열은 그 부위만 빼고 평균한다")
    void unknownGradeIsSkipped() {
        var categories = mapper.toCategories(event(
                new AnalysisCompletedV1.AnalysisCompletedV1MetricsForehead("weird", "0"),
                new AnalysisCompletedV1.AnalysisCompletedV1MetricsGlabella("6"),
                new AnalysisCompletedV1.AnalysisCompletedV1MetricsEyes("6", 23.6),
                new AnalysisCompletedV1.AnalysisCompletedV1MetricsCheeks(1325.0, "≤1", "0")));

        assertThat(scoreOf(categories, "wrinkle_score")).isEqualTo(0.0);
        assertThat(scoreOf(categories, "pores_score")).isEqualTo(1.0);
        assertThat(scoreOf(categories, "melanin_score")).isEqualTo(1.0);
    }

    @Test
    @DisplayName("등급을 하나도 해석하지 못하면 예외 — 워커 변경을 조용히 넘기지 않는다")
    void nothingMappableIsAnError() {
        assertThatThrownBy(() -> mapper.toCategories(event(
                new AnalysisCompletedV1.AnalysisCompletedV1MetricsForehead("x", "x"),
                new AnalysisCompletedV1.AnalysisCompletedV1MetricsGlabella("x"),
                new AnalysisCompletedV1.AnalysisCompletedV1MetricsEyes("x", 0.0),
                new AnalysisCompletedV1.AnalysisCompletedV1MetricsCheeks(0.0, "x", "x"))))
                .isInstanceOf(IllegalStateException.class);
    }

    private static double scoreOf(java.util.List<CategoryScore> categories, String key) {
        return categories.stream().filter(c -> c.key().equals(key)).findFirst().orElseThrow().score();
    }

    static AnalysisCompletedV1 event(AnalysisCompletedV1.AnalysisCompletedV1MetricsForehead forehead,
                                     AnalysisCompletedV1.AnalysisCompletedV1MetricsGlabella glabella,
                                     AnalysisCompletedV1.AnalysisCompletedV1MetricsEyes eyes,
                                     AnalysisCompletedV1.AnalysisCompletedV1MetricsCheeks cheeks) {
        return new AnalysisCompletedV1(
                "evt-1", AnalysisCompletedV1.EVENT_TYPE, AnalysisCompletedV1.SCHEMA_VERSION,
                Instant.parse("2026-10-16T01:30:04Z"), "req-1",
                AnalysisCompletedV1.AnalysisCompletedV1Status.SUCCEEDED, null,
                71.0,
                new AnalysisCompletedV1.AnalysisCompletedV1RegionScores(78.0, 74.0, 65.0, 68.0),
                new AnalysisCompletedV1.AnalysisCompletedV1Metrics(forehead, glabella, eyes, cheeks),
                34.8, "skin v2 2026-10-04");
    }
}
