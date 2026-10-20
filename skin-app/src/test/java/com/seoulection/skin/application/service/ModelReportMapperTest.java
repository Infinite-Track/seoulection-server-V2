package com.seoulection.skin.application.service;

import com.seoulection.contract.skin.AnalysisCompletedV1;
import com.seoulection.contract.skin.AnalysisCompletedV1.AnalysisCompletedV1MetricsValue;
import com.seoulection.skin.domain.enums.PhotoAnalysisProvider;
import com.seoulection.skin.domain.vo.CategoryScore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class ModelReportMapperTest {

    private final ModelReportMapper mapper = new ModelReportMapper();

    @Test
    @DisplayName("★ 부위별 등급을 지표마다 평균해 모공·주름·색소 세 지표를 만든다 — 0~100 점수·개수·Ra 는 쓰지 않는다")
    void averagesRegionGradesIntoThreeCategories() {
        var categories = mapper.toCategories(event(sampleMetrics()));

        assertThat(categories).extracting(CategoryScore::key)
                .containsExactly("pores_score", "wrinkle_score", "melanin_score");
        assertThat(scoreOf(categories, "pores_score")).isCloseTo(1.0 - 2.0 / 3, within(1e-9));    // "3" = 4단계 중 인덱스 2
        assertThat(scoreOf(categories, "wrinkle_score"))
                .isCloseTo(((1.0 - 2.0 / 6) + (1.0 - 1.0 / 6) + (1.0 - 2.0 / 6)) / 3, within(1e-9)); // 이마·미간·왼눈
        assertThat(scoreOf(categories, "melanin_score")).isCloseTo(1.0 - 1.0 / 4, within(1e-9)); // 이마·왼볼 둘 다 "1"
        assertThat(categories).allSatisfy(c -> assertThat(c.level()).isNull());
    }

    @Test
    @DisplayName("🔴 매퍼가 만드는 지표 = 자체 모델이 믿는 지표(PhotoAnalysisProvider.MODEL) — 한쪽만 고치면 설문이 그 지표를 안 묻거나 두 번 묻는다")
    void producedKeysEqualTrustedKeys() {
        var categories = mapper.toCategories(event(sampleMetrics()));

        assertThat(categories).extracting(CategoryScore::key)
                .containsExactlyInAnyOrderElementsOf(PhotoAnalysisProvider.MODEL.trustedCategoryKeys());
    }

    @Test
    @DisplayName("모르는 등급 문자열은 그 부위만 빼고, 그 지표를 가진 부위가 하나도 없으면 지표를 뺀다")
    void skipsUnknownGradesPerRegion() {
        Map<String, AnalysisCompletedV1MetricsValue> metrics = new LinkedHashMap<>();
        metrics.put("forehead", new AnalysisCompletedV1MetricsValue(null, null, "weird", null, "≥4"));
        metrics.put("glabella", new AnalysisCompletedV1MetricsValue(null, null, "0", null, null));

        var categories = mapper.toCategories(event(metrics));

        assertThat(categories).extracting(CategoryScore::key).containsExactly("wrinkle_score", "melanin_score");
        assertThat(scoreOf(categories, "wrinkle_score")).isEqualTo(1.0);
        assertThat(scoreOf(categories, "melanin_score")).isEqualTo(0.0);
    }

    @Test
    @DisplayName("등급을 하나도 해석하지 못하거나 metrics 가 없으면 예외 — 워커 변경을 조용히 넘기지 않는다")
    void nothingMappableIsAnError() {
        Map<String, AnalysisCompletedV1MetricsValue> unreadable = new HashMap<>();
        unreadable.put("forehead", new AnalysisCompletedV1MetricsValue(null, "x", "x", null, "x"));
        unreadable.put("rightCheek", null);

        assertThatThrownBy(() -> mapper.toCategories(event(unreadable))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> mapper.toCategories(event(null))).isInstanceOf(IllegalStateException.class);
    }

    private static double scoreOf(List<CategoryScore> categories, String key) {
        return categories.stream().filter(c -> c.key().equals(key)).findFirst().orElseThrow().score();
    }

    /** 계약 레포 examples/skin/analysis-completed.v1.succeeded.json 의 metrics. 크롭을 못 얻은 부위는 null. */
    static Map<String, AnalysisCompletedV1MetricsValue> sampleMetrics() {
        Map<String, AnalysisCompletedV1MetricsValue> metrics = new LinkedHashMap<>();
        metrics.put("forehead", new AnalysisCompletedV1MetricsValue(null, null, "2", null, "1"));
        metrics.put("glabella", new AnalysisCompletedV1MetricsValue(null, null, "1", null, null));
        metrics.put("leftEye", new AnalysisCompletedV1MetricsValue(null, null, "2", 23.6, null));
        metrics.put("leftCheek", new AnalysisCompletedV1MetricsValue(1325, "3", null, null, "1"));
        metrics.put("rightCheek", null);
        return metrics;
    }

    /** 워커가 보내는 모양 그대로 — 봉투(eventId·eventType·schemaVersion·occurredAt)·usedViews 가 없다. */
    static AnalysisCompletedV1 event(Map<String, AnalysisCompletedV1MetricsValue> metrics) {
        return new AnalysisCompletedV1(
                null, null, null, null, "req-1",
                AnalysisCompletedV1.AnalysisCompletedV1Status.SUCCEEDED, null, null,
                71, Map.of("forehead", 78), metrics, 34.8,
                "skin v2 2026-10-04", null);
    }
}
