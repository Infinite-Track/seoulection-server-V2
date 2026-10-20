package com.seoulection.skin.adapter.out.analyzer.model;

import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.service.ModelReportMapper;
import com.seoulection.skin.domain.exception.SkinAnalysisException;
import com.seoulection.skin.domain.exception.SkinAnalysisException.Reason;
import com.seoulection.skin.domain.vo.CategoryScore;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** 실제 HTTP 로 가짜 모델 서버를 띄워 요청 모양과 응답 해석을 본다. */
class ModelHttpSkinAnalyzerTest {

    private HttpServer server;
    private final AtomicReference<String> requestBody = new AtomicReference<>();

    private ModelHttpSkinAnalyzer analyzerReturning(int status, String json) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/analyze", exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.ISO_8859_1));
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        return new ModelHttpSkinAnalyzer(new ObjectMapper(), new ModelReportMapper(),
                "http://127.0.0.1:" + server.getAddress().getPort() + "/");
    }

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
        requestBody.set(null);
    }

    private static final String SUCCEEDED = """
            {"requestId":"http-1","status":"SUCCEEDED","failureReason":null,"failureDetail":null,"totalScore":71,
             "regionScores":{"forehead":78,"glabella":74,"leftEye":65,"rightEye":66,"leftCheek":68,"rightCheek":null},
             "metrics":{"forehead":{"wrinkleGrade":"2","pigmentGrade":"1"},"glabella":{"wrinkleGrade":"1"},
                        "leftEye":{"wrinkleGrade":"2","wrinkleRa":23.6},"rightEye":{"wrinkleGrade":"2","wrinkleRa":22.9},
                        "leftCheek":{"poreCount":1325,"poreGrade":"3","pigmentGrade":"1"},"rightCheek":null},
             "skinAge":34.8,"modelVersion":"skin v2 2026-10-04"}""";

    private static SkinImageSet threePhotos() {
        return new SkinImageSet(new byte[]{1}, new byte[]{2}, new byte[]{3});
    }

    private static String failed(String reason) {
        return """
                {"requestId":"http-1","status":"FAILED","failureReason":"%s","failureDetail":"x","totalScore":null,
                 "regionScores":null,"metrics":null,"skinAge":null,"modelVersion":"skin v2 2026-10-04"}""".formatted(reason);
    }

    @Test
    @DisplayName("★ 모델 서버 응답(완료 이벤트와 같은 모양)을 회원과 같은 매퍼로 세 지표로 바꾸고, userId·front·left·right 를 multipart 로 보낸다")
    void readsWorkerShapedResponse() throws IOException {
        var analyzer = analyzerReturning(200, SUCCEEDED);

        var result = analyzer.analyze(threePhotos());

        assertThat(result.provider()).isEqualTo("model");
        assertThat(result.report().skinType()).isNull();
        assertThat(result.report().categories()).extracting(CategoryScore::key)
                .containsExactly("pores_score", "wrinkle_score", "melanin_score");
        assertThat(result.report().categories().getFirst().score()).isCloseTo(1.0 - 2.0 / 3, within(1e-9)); // 왼볼 "3"
        assertThat(result.rawResponse().getString("modelVersion")).isEqualTo("skin v2 2026-10-04");
        assertThat(requestBody.get()).contains("name=\"userId\"", "name=\"front\"", "name=\"left\"", "name=\"right\"");
    }

    @Test
    @DisplayName("측면이 없으면 모델 서버를 부르지 않고 사진 문제로 거절한다 — 모델이 세 방향을 모두 요구한다")
    void rejectsWithoutSidePhotos() throws IOException {
        var analyzer = analyzerReturning(200, SUCCEEDED);

        assertThatThrownBy(() -> analyzer.analyze(SkinImageSet.frontOnly(new byte[]{1})))
                .isInstanceOfSatisfying(SkinAnalysisException.class, e -> assertThat(e.reason()).isEqualTo(Reason.BAD_IMAGE));
        assertThat(requestBody.get()).as("모델 서버를 부르지 않았다").isNull();
    }

    @Test
    @DisplayName("본문의 실패 코드: NO_FACE → 얼굴 미검출, LOW_QUALITY·INVALID_REQUEST → 사진 문제, MODEL_ERROR → 모델 서버 문제")
    void classifiesFailuresInBody() throws IOException {
        for (var c : new String[][]{{"NO_FACE", "NO_FACE"}, {"LOW_QUALITY", "BAD_IMAGE"},
                {"INVALID_REQUEST", "BAD_IMAGE"}, {"MODEL_ERROR", "ANALYZER_UNAVAILABLE"}}) {
            var analyzer = analyzerReturning(200, failed(c[0]));
            assertThatThrownBy(() -> analyzer.analyze(threePhotos()))
                    .as(c[0])
                    .isInstanceOfSatisfying(SkinAnalysisException.class,
                            e -> assertThat(e.reason()).isEqualTo(Reason.valueOf(c[1])));
            stop();
        }
    }

    @Test
    @DisplayName("HTTP 422 → 사진 문제, 5xx·해석 불가 → 모델 서버 문제")
    void classifiesHttpErrors() throws IOException {
        assertThatThrownBy(() -> analyzerReturning(422, "{\"detail\":\"field required\"}").analyze(threePhotos()))
                .isInstanceOfSatisfying(SkinAnalysisException.class, e -> assertThat(e.reason()).isEqualTo(Reason.BAD_IMAGE));
        stop();
        assertThatThrownBy(() -> analyzerReturning(500, "{}").analyze(threePhotos()))
                .isInstanceOfSatisfying(SkinAnalysisException.class, e -> assertThat(e.reason()).isEqualTo(Reason.ANALYZER_UNAVAILABLE));
        stop();
        assertThatThrownBy(() -> analyzerReturning(200, "not json").analyze(threePhotos()))
                .isInstanceOfSatisfying(SkinAnalysisException.class, e -> assertThat(e.reason()).isEqualTo(Reason.ANALYZER_UNAVAILABLE));
    }

    @Test
    @DisplayName("모델 주소가 비어 있으면 기동 실패")
    void blankUrlFailsFast() {
        assertThatThrownBy(() -> new ModelHttpSkinAnalyzer(new ObjectMapper(), new ModelReportMapper(), " "))
                .isInstanceOf(IllegalStateException.class);
    }
}
