package com.seoulection.skin.infrastructure.analyzer.ailabtools;

import com.seoulection.skin.application.dto.result.SkinCategoryReport;
import com.seoulection.skin.domain.vo.CategoryScore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.io.InputStream;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 실제 AILabTools 응답(golden sample)으로 11지표 1:1 매핑을 검증한다.
 * 외부 호출 없이 src/test/resources/ailabtools-sample.json만으로 동작 → 빠르고 결정적.
 *
 * <p>점수는 0.0~1.0 double이라 부동소수 오차가 있으므로 정확 일치 대신 델타 비교한다.
 */
class AiLabToolsReportMapperTest {

    private static final double DELTA = 1e-9;
    private static final Instant ANALYZED_AT = Instant.parse("2026-06-24T00:00:00Z");

    private final AiLabToolsReportMapper mapper = new AiLabToolsReportMapper();
    private final ObjectMapper objectMapper = new ObjectMapper();

    private SkinCategoryReport report;

    @BeforeEach
    void setUp() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/ailabtools-sample.json")) {
            AiLabToolsResponse response = objectMapper.readValue(in, AiLabToolsResponse.class);
            report = mapper.toReport(response, ANALYZED_AT);
        }
    }

    @Test
    @DisplayName("skin_type=2 는 중성/normal 로 매핑된다")
    void mapsSkinType() {
        assertEquals("중성", report.skinType());
        assertEquals("normal", report.skinTypeCode());
    }

    @Test
    @DisplayName("11개 지표가 enum(=score_info) 순서로 모두 채워진다")
    void hasElevenMetricsInOrder() {
        assertEquals(11, report.categories().size());
        assertEquals(
                List.of("water_score", "oily_intensity_score", "pores_score", "blackhead_score",
                        "acne_score", "wrinkle_score", "dark_circle_score", "sensitivity_score",
                        "melanin_score", "rough_score", "red_spot_score"),
                report.categories().stream().map(CategoryScore::key).toList());
    }

    @Test
    @DisplayName("score_info 원본 값이 1:1로 0~1 건강도(/100)로 환산된다")
    void mapsScores() {
        assertEquals(0.99, scoreOf("water_score"), DELTA);
        assertEquals(0.45, scoreOf("oily_intensity_score"), DELTA);
        assertEquals(1.00, scoreOf("pores_score"), DELTA);
        assertEquals(1.00, scoreOf("blackhead_score"), DELTA);
        assertEquals(1.00, scoreOf("acne_score"), DELTA);
        assertEquals(0.92, scoreOf("wrinkle_score"), DELTA);
        assertEquals(0.76, scoreOf("dark_circle_score"), DELTA);
        assertEquals(0.83, scoreOf("sensitivity_score"), DELTA);
        assertEquals(0.98, scoreOf("melanin_score"), DELTA);
        assertEquals(0.91, scoreOf("rough_score"), DELTA);
        assertEquals(0.91, scoreOf("red_spot_score"), DELTA);
    }

    @Test
    @DisplayName("가장 낮은 점수 3개가 핵심 고민으로 뽑힌다")
    void picksLowestThreeConcerns() {
        assertEquals(
                List.of("oily_intensity_score", "dark_circle_score", "sensitivity_score"),
                report.topConcerns());
    }

    @Test
    @DisplayName("analyzedAt 이 전달한 값으로 채워진다")
    void carriesAnalyzedAt() {
        assertEquals(ANALYZED_AT, report.analyzedAt());
    }

    private CategoryScore categoryOf(String key) {
        return report.categories().stream()
                .filter(c -> c.key().equals(key))
                .findFirst().orElseThrow();
    }

    private double scoreOf(String key) {
        return categoryOf(key).score();
    }
}
