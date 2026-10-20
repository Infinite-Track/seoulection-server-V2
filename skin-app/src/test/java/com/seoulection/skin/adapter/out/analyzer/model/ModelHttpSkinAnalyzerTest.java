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
        }
    }

    @Test
    @DisplayName("★ 모델 원래 출력(pore_grade 등)을 읽어 세 지표로 바꾸고, user_id·front·left·right 를 multipart 로 보낸다")
    void readsFlatModelOutput() throws IOException {
        var analyzer = analyzerReturning(200, """
                {"model_version":"skin v2 2026-10-04","pore_grade":{"grade":"3","expected":2.17},
                 "wrinkle_grade":{"grade":"2","expected":1.89},"pigment_grade":{"grade":"1","expected":1.23},"age":31}""");

        var result = analyzer.analyze(new SkinImageSet(new byte[]{1}, new byte[]{2}, new byte[]{3}));

        assertThat(result.provider()).isEqualTo("model");
        assertThat(result.report().skinType()).isNull();
        assertThat(result.report().categories()).extracting(CategoryScore::key)
                .containsExactly("pores_score", "wrinkle_score", "melanin_score");
        assertThat(result.report().categories().getFirst().score()).isCloseTo(1.0 - 2.17 / 3, within(1e-9));
        assertThat(result.rawResponse().getString("model_version")).isEqualTo("skin v2 2026-10-04");
        assertThat(requestBody.get()).contains("name=\"user_id\"", "name=\"front\"", "name=\"left\"", "name=\"right\"");
    }

    @Test
    @DisplayName("완료 이벤트와 같은 totalScore 모양도 읽는다")
    void readsTotalScoreShape() throws IOException {
        var analyzer = analyzerReturning(200, """
                {"totalScore":{"poreGrade":{"grade":"2","expected":null},"pigmentGrade":{"grade":"0"}}}""");

        var result = analyzer.analyze(SkinImageSet.frontOnly(new byte[]{1}));

        assertThat(result.report().categories()).extracting(CategoryScore::key).containsExactly("pores_score", "melanin_score");
        assertThat(requestBody.get()).doesNotContain("name=\"left\"");
    }

    @Test
    @DisplayName("422 + face → 얼굴 미검출, 그 밖 422 → 사진 문제, 5xx·해석 불가 → 모델 서버 문제")
    void classifiesErrors() throws IOException {
        assertThatThrownBy(() -> analyzerReturning(422, "{\"detail\":\"no face detected\"}").analyze(SkinImageSet.frontOnly(new byte[]{1})))
                .isInstanceOfSatisfying(SkinAnalysisException.class, e -> assertThat(e.reason()).isEqualTo(Reason.NO_FACE));
        stop();
        assertThatThrownBy(() -> analyzerReturning(422, "{\"detail\":\"bad file\"}").analyze(SkinImageSet.frontOnly(new byte[]{1})))
                .isInstanceOfSatisfying(SkinAnalysisException.class, e -> assertThat(e.reason()).isEqualTo(Reason.BAD_IMAGE));
        stop();
        assertThatThrownBy(() -> analyzerReturning(500, "{}").analyze(SkinImageSet.frontOnly(new byte[]{1})))
                .isInstanceOfSatisfying(SkinAnalysisException.class, e -> assertThat(e.reason()).isEqualTo(Reason.ANALYZER_UNAVAILABLE));
        stop();
        assertThatThrownBy(() -> analyzerReturning(200, "{\"unexpected\":true}").analyze(SkinImageSet.frontOnly(new byte[]{1})))
                .isInstanceOfSatisfying(SkinAnalysisException.class, e -> assertThat(e.reason()).isEqualTo(Reason.ANALYZER_UNAVAILABLE));
    }

    @Test
    @DisplayName("모델 주소가 비어 있으면 기동 실패")
    void blankUrlFailsFast() {
        assertThatThrownBy(() -> new ModelHttpSkinAnalyzer(new ObjectMapper(), new ModelReportMapper(), " "))
                .isInstanceOf(IllegalStateException.class);
    }
}
