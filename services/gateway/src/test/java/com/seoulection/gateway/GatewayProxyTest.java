package com.seoulection.gateway;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 라우팅이 <b>실제로 프록시하는지</b> 확인한다.
 *
 * <p>🔴 <b>왜 이 테스트가 따로 필요한가:</b> 다른 테스트들은 라우팅 설정을 "내가 쓴 프로퍼티를 내가 읽는"
 * 방식으로 확인한다 — 접두사(`spring.cloud.gateway.server.webmvc.routes`)가 통째로 틀려서
 * <b>라우트가 하나도 등록되지 않아도 그 테스트들은 전부 통과한다</b>(매칭 실패는 404 인데,
 * 공개 경로 테스트의 판정 기준이 "401 이 아님"이라 404 도 통과한다). 2026-09-03 실측으로 확인한 구멍이다.
 *
 * <p>그래서 여기서는 진짜 하류 서버를 띄우고 <b>거기까지 요청이 도달했는지</b>를 본다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayProxyTest {

    private static HttpServer identityStub;
    private static HttpServer monolithStub;
    private static final List<String> identityHits = new ArrayList<>();
    private static final List<String> monolithHits = new ArrayList<>();

    @LocalServerPort
    int gatewayPort;

    @BeforeAll
    static void startStubs() throws IOException {
        identityStub = stub(identityHits, "identity");
        monolithStub = stub(monolithHits, "monolith");
    }

    @AfterAll
    static void stopStubs() {
        identityStub.stop(0);
        monolithStub.stop(0);
    }

    @DynamicPropertySource
    static void routes(DynamicPropertyRegistry registry) {
        // ⚠️ @TestConfiguration 안에 두면 적용되지 않는다 — 테스트 클래스에서만 발견된다(#34).
        registry.add("GATEWAY_IDENTITY_URI",
                () -> "http://127.0.0.1:" + identityStub.getAddress().getPort());
        registry.add("GATEWAY_MONOLITH_URI",
                () -> "http://127.0.0.1:" + monolithStub.getAddress().getPort());
    }

    @Test
    @DisplayName("공개 경로가 의도한 하류 서비스에 실제로 도달한다")
    void publicPathsReachTheirService() {
        get("/api/v1/legal/TERMS_OF_SERVICE");
        get("/api/v1/home");

        assertThat(identityHits).contains("/api/v1/legal/TERMS_OF_SERVICE");
        assertThat(monolithHits).contains("/api/v1/home");
    }

    @Test
    @DisplayName("🔴 identity 경로와 모놀리스 경로가 서로 다른 서비스로 간다")
    void identityAndMonolithAreNotCrossed() {
        get("/api/v1/products");

        assertThat(monolithHits).contains("/api/v1/products");
        assertThat(identityHits).doesNotContain("/api/v1/products");
    }

    @Test
    @DisplayName("추적 식별자가 하류로 전파된다 — 요청 방향이다")
    void traceparentReachesDownstream() {
        get("/api/v1/home");

        assertThat(traceparents).isNotEmpty();
        assertThat(traceparents.get(traceparents.size() - 1))
                .matches("^[0-9a-f]{2}-[0-9a-f]{32}-[0-9a-f]{16}-[0-9a-f]{2}$");
    }

    private static final List<String> traceparents = new ArrayList<>();

    private void get(String path) {
        try {
            RestClient.create().get()
                    .uri("http://127.0.0.1:" + gatewayPort + path)
                    .retrieve().toBodilessEntity();
        } catch (RuntimeException ignored) {
            // 상태코드는 여기서 보지 않는다 — "하류에 닿았는가"만이 관심사다.
        }
    }

    private static HttpServer stub(List<String> hits, String name) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            hits.add(exchange.getRequestURI().getPath());
            String tp = exchange.getRequestHeaders().getFirst("traceparent");
            if (tp != null) {
                traceparents.add(tp);
            }
            byte[] body = ("{\"stub\":\"" + name + "\"}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(HttpStatus.OK.value(), body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.start();
        return server;
    }
}
