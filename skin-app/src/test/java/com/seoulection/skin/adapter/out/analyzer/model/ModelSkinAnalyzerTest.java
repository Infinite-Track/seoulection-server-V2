package com.seoulection.skin.adapter.out.analyzer.model;

import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.dto.result.SkinAnalysisResult;
import com.seoulection.skin.domain.enums.SkinType;
import com.seoulection.skin.domain.exception.SkinAnalysisException;
import com.seoulection.skin.domain.exception.SkinAnalysisException.Reason;
import com.seoulection.skin.adapter.out.analyzer.StubHttpServer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 자체 모델 분석기 — 호출 계약(요청 파트·응답 변환·에러 분류)을 실제 HTTP로 확인한다.
 */
class ModelSkinAnalyzerTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final byte[] PHOTO = "photo".getBytes();

    private static final String OK_BODY = """
            {"model_version":"2026.10.0","skin_type":"combination","scores":{
              "water_score":0.72,"oily_intensity_score":0.55,"pores_score":0.61,"blackhead_score":0.80,
              "acne_score":0.66,"wrinkle_score":0.90,"sensitivity_score":0.58,"melanin_score":0.70,
              "rough_score":0.64,"red_spot_score":0.77}}
            """;

    private ModelSkinAnalyzer analyzerFor(StubHttpServer server) {
        return new ModelSkinAnalyzer(JSON, server.baseUrl() + "/"); // 끝 슬래시도 정리되는지 겸사겸사
    }

    @Test
    @DisplayName("성공 응답을 리포트로 옮기고 원본(model_version 포함)을 provider=model로 보관한다")
    void analyze_mapsResponse() throws Exception {
        try (StubHttpServer server = StubHttpServer.respond(200, OK_BODY)) {
            SkinAnalysisResult result = analyzerFor(server).analyze(SkinImageSet.frontOnly(PHOTO));

            assertThat(result.provider()).isEqualTo("model");
            assertThat(result.report().skinType()).isEqualTo(SkinType.COMBINATION.displayName());
            assertThat(result.report().categories()).hasSize(10);
            assertThat(result.report().categories().get(0).key()).isEqualTo("water_score");
            assertThat(result.rawResponse().getString("model_version")).isEqualTo("2026.10.0");
        }
    }

    @Test
    @DisplayName("정면만이면 front 파트만, 측면이 있으면 left·right 파트도 보낸다")
    void analyze_sendsSidePartsOnlyWhenPresent() throws Exception {
        try (StubHttpServer server = StubHttpServer.respond(200, OK_BODY)) {
            ModelSkinAnalyzer analyzer = analyzerFor(server);

            analyzer.analyze(SkinImageSet.frontOnly(PHOTO));
            assertThat(server.hasPart("front")).isTrue();
            assertThat(server.hasPart("left")).isFalse();
            assertThat(server.hasPart("right")).isFalse();

            analyzer.analyze(new SkinImageSet(PHOTO, PHOTO, PHOTO));
            assertThat(server.hasPart("front")).isTrue();
            assertThat(server.hasPart("left")).isTrue();
            assertThat(server.hasPart("right")).isTrue();
        }
    }

    @Test
    @DisplayName("422 NO_FACE → NO_FACE, 422 그 밖의 코드 → BAD_IMAGE (사용자가 고칠 수 있는 사진 문제)")
    void analyze_422_classifiedByErrorCode() throws Exception {
        try (StubHttpServer server = StubHttpServer.respond(422,
                "{\"error\":{\"code\":\"NO_FACE\",\"message\":\"no face\"}}")) {
            assertThatThrownBy(() -> analyzerFor(server).analyze(SkinImageSet.frontOnly(PHOTO)))
                    .isInstanceOfSatisfying(SkinAnalysisException.class,
                            e -> assertThat(e.reason()).isEqualTo(Reason.NO_FACE));
        }
        try (StubHttpServer server = StubHttpServer.respond(422,
                "{\"error\":{\"code\":\"BAD_IMAGE\",\"message\":\"too dark\"}}")) {
            assertThatThrownBy(() -> analyzerFor(server).analyze(SkinImageSet.frontOnly(PHOTO)))
                    .isInstanceOfSatisfying(SkinAnalysisException.class,
                            e -> assertThat(e.reason()).isEqualTo(Reason.BAD_IMAGE));
        }
    }

    @Test
    @DisplayName("5xx·계약 밖 4xx는 모델 서버 쪽 문제 → ANALYZER_UNAVAILABLE")
    void analyze_serverErrors_areUnavailable() throws Exception {
        for (int status : new int[]{500, 400}) {
            try (StubHttpServer server = StubHttpServer.respond(status, "{}")) {
                assertThatThrownBy(() -> analyzerFor(server).analyze(SkinImageSet.frontOnly(PHOTO)))
                        .isInstanceOfSatisfying(SkinAnalysisException.class,
                                e -> assertThat(e.reason()).isEqualTo(Reason.ANALYZER_UNAVAILABLE));
            }
        }
    }

    @Test
    @DisplayName("점수 누락·범위 밖·모르는 skin_type은 계약 위반 → ANALYZER_UNAVAILABLE")
    void analyze_contractViolation_isUnavailable() throws Exception {
        String missingScore = OK_BODY.replace("\"red_spot_score\":0.77", "\"unknown\":0.1");
        String outOfRange = OK_BODY.replace("0.72", "72");
        String unknownType = OK_BODY.replace("combination", "alien");

        for (String body : new String[]{missingScore, outOfRange, unknownType, "not-json"}) {
            try (StubHttpServer server = StubHttpServer.respond(200, body)) {
                assertThatThrownBy(() -> analyzerFor(server).analyze(SkinImageSet.frontOnly(PHOTO)))
                        .isInstanceOfSatisfying(SkinAnalysisException.class,
                                e -> assertThat(e.reason()).isEqualTo(Reason.ANALYZER_UNAVAILABLE));
            }
        }
    }

    @Test
    @DisplayName("SKIN_MODEL_URL이 비어 있으면 생성(=기동) 자체가 실패한다")
    void constructor_requiresBaseUrl() {
        assertThatThrownBy(() -> new ModelSkinAnalyzer(JSON, ""))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new ModelSkinAnalyzer(JSON, "  "))
                .isInstanceOf(IllegalStateException.class);
    }
}
