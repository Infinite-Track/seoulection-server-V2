package com.seoulection.skin.adapter.out.analyzer.ailabtools;

import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.adapter.out.analyzer.StubHttpServer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AILabTools 분석기의 <b>요청 모양</b> 검증 — 측면 사진을 AILabTools 필드 이름으로 옮기는지.
 * 응답 매핑은 {@link AiLabToolsReportMapperTest}, 에러 분류는 {@link AiLabToolsErrorsTest}가 다룬다.
 */
class AiLabToolsSkinAnalyzerTest {

    private static final byte[] PHOTO = "photo".getBytes();

    private static String sample() throws Exception {
        try (InputStream in = AiLabToolsSkinAnalyzerTest.class.getResourceAsStream("/ailabtools-sample.json")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static AiLabToolsSkinAnalyzer analyzerFor(StubHttpServer server) {
        return new AiLabToolsSkinAnalyzer(new AiLabToolsReportMapper(), new ObjectMapper(),
                server.baseUrl() + "/skin-analysis-pro", "test-key");
    }

    @Test
    @DisplayName("정면만이면 image 파트만 보낸다 — 측면 필드·턱선 요청 없음(기존 요청과 동일)")
    void frontOnly_sendsImageOnly() throws Exception {
        try (StubHttpServer server = StubHttpServer.respond(200, sample())) {
            analyzerFor(server).analyze(SkinImageSet.frontOnly(PHOTO));

            assertThat(server.hasPart("image")).isTrue();
            assertThat(server.hasPart("left_side_image")).isFalse();
            assertThat(server.hasPart("right_side_image")).isFalse();
            assertThat(server.hasPart("return_side_results")).isFalse();
        }
    }

    @Test
    @DisplayName("측면이 있으면 left_side_image·right_side_image와 턱선 결과 요청을 함께 보낸다")
    void withSides_sendsSideImages() throws Exception {
        try (StubHttpServer server = StubHttpServer.respond(200, sample())) {
            analyzerFor(server).analyze(new SkinImageSet(PHOTO, PHOTO, PHOTO));

            assertThat(server.hasPart("image")).isTrue();
            assertThat(server.hasPart("left_side_image")).isTrue();
            assertThat(server.hasPart("right_side_image")).isTrue();
            assertThat(server.hasPart("return_side_results")).isTrue();
            assertThat(server.lastRequestBody()).contains("jawline_info");
        }
    }
}
