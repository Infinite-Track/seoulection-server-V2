package com.seoulection.skin.application.service;

import com.seoulection.contract.skin.AnalysisCompletedV1;
import com.seoulection.contract.skin.AnalysisCompletedV1.AnalysisCompletedV1TotalScore;
import com.seoulection.contract.skin.AnalysisCompletedV1.AnalysisCompletedV1TotalScorePigmentGrade;
import com.seoulection.contract.skin.AnalysisCompletedV1.AnalysisCompletedV1TotalScorePoreGrade;
import com.seoulection.contract.skin.AnalysisCompletedV1.AnalysisCompletedV1TotalScoreWrinkleGrade;
import com.seoulection.skin.domain.vo.CategoryScore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class ModelReportMapperTest {

    private final ModelReportMapper mapper = new ModelReportMapper();

    @Test
    @DisplayName("★ 얼굴 전체 등급의 기대값(expected)으로 모공·주름·색소 세 지표를 만든다 — 부위별 결과는 쓰지 않는다")
    void mapsTotalScoreExpectedToThreeCategories() {
        var categories = mapper.toCategories(event(total("3", 2.17, "2", 1.89, "1", 1.23)));

        assertThat(categories).extracting(CategoryScore::key)
                .containsExactly("pores_score", "wrinkle_score", "melanin_score");
        assertThat(scoreOf(categories, "pores_score")).isCloseTo(1.0 - 2.17 / 3, within(1e-9));   // 4단계
        assertThat(scoreOf(categories, "wrinkle_score")).isCloseTo(1.0 - 1.89 / 6, within(1e-9)); // 7단계
        assertThat(scoreOf(categories, "melanin_score")).isCloseTo(1.0 - 1.23 / 4, within(1e-9)); // 5단계
        assertThat(categories).allSatisfy(c -> assertThat(c.level()).isNull());
    }

    @Test
    @DisplayName("기대값이 없으면 등급 문자열로, 그것도 모르는 값이면 그 지표만 뺀다")
    void fallsBackToGradeStringAndSkipsUnknown() {
        var categories = mapper.toCategories(event(total("≥4", null, "weird", null, "0", null)));

        assertThat(categories).extracting(CategoryScore::key).containsExactly("pores_score", "melanin_score");
        assertThat(scoreOf(categories, "pores_score")).isEqualTo(0.0);
        assertThat(scoreOf(categories, "melanin_score")).isEqualTo(1.0);
    }

    @Test
    @DisplayName("범위 밖 기대값은 양 끝으로 접는다")
    void clampsExpectedOutOfRange() {
        var categories = mapper.toCategories(event(total("≥4", 9.0, "0", -1.0, "2", 2.0)));

        assertThat(scoreOf(categories, "pores_score")).isEqualTo(0.0);
        assertThat(scoreOf(categories, "wrinkle_score")).isEqualTo(1.0);
        assertThat(scoreOf(categories, "melanin_score")).isEqualTo(0.5);
    }

    @Test
    @DisplayName("등급을 하나도 해석하지 못하면 예외 — 워커 변경을 조용히 넘기지 않는다")
    void nothingMappableIsAnError() {
        assertThatThrownBy(() -> mapper.toCategories(event(total("x", null, "x", null, "x", null))))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> mapper.toCategories(event(null)))
                .isInstanceOf(IllegalStateException.class);
    }

    private static double scoreOf(List<CategoryScore> categories, String key) {
        return categories.stream().filter(c -> c.key().equals(key)).findFirst().orElseThrow().score();
    }

    static AnalysisCompletedV1TotalScore total(String pore, Double poreExpected, String wrinkle, Double wrinkleExpected,
                                              String pigment, Double pigmentExpected) {
        return new AnalysisCompletedV1TotalScore(
                new AnalysisCompletedV1TotalScorePoreGrade(pore, poreExpected),
                new AnalysisCompletedV1TotalScoreWrinkleGrade(wrinkle, wrinkleExpected),
                new AnalysisCompletedV1TotalScorePigmentGrade(pigment, pigmentExpected),
                1324.68, 23.58, 34.84);
    }

    /** 부위별 결과는 매퍼가 쓰지 않으므로 비워 둔다. */
    static AnalysisCompletedV1 event(AnalysisCompletedV1TotalScore total) {
        return new AnalysisCompletedV1(
                "evt-1", AnalysisCompletedV1.EVENT_TYPE, AnalysisCompletedV1.SCHEMA_VERSION,
                Instant.parse("2026-10-16T01:30:04Z"), "req-1",
                AnalysisCompletedV1.AnalysisCompletedV1Status.SUCCEEDED, null,
                "skin v2 2026-10-04",
                List.of(AnalysisCompletedV1.AnalysisCompletedV1UsedViewsItem.front,
                        AnalysisCompletedV1.AnalysisCompletedV1UsedViewsItem.left,
                        AnalysisCompletedV1.AnalysisCompletedV1UsedViewsItem.right),
                total, null);
    }
}
