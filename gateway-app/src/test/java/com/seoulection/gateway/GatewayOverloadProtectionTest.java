package com.seoulection.gateway;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 과부하 보호 두 가지를 <b>진짜 하류(느린 스텁)</b>로 확인한다.
 *
 * <ul>
 *   <li>경로별 동시 요청 상한이 차면 기다리지 않고 503 + {@code Retry-After} — 하류까지 가지 않는다.</li>
 *   <li>하류가 read-timeout 보다 늦으면 504 — 연결 실패(503)와 구분된다.</li>
 * </ul>
 *
 * <p>MockMvc 로는 안 된다 — 동시성은 실제 커넥터와 스레드에서만 생긴다. 상한 확인은 하류가 <b>래치로 붙잡고 있는 동안</b>
 * 두 번째 요청을 보내 시간에 기대지 않는다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayOverloadProtectionTest {

    private static HttpServer skinStub;
    private static HttpServer productStub;
    private static final CountDownLatch analysisArrived = new CountDownLatch(1);
    private static final CountDownLatch releaseAnalysis = new CountDownLatch(1);

    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @LocalServerPort
    int gatewayPort;

    @BeforeAll
    static void startStubs() throws IOException {
        skinStub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        skinStub.setExecutor(Executors.newCachedThreadPool());
        skinStub.createContext("/", exchange -> {
            analysisArrived.countDown();
            try {
                releaseAnalysis.await(10, TimeUnit.SECONDS); // 모델 대기를 흉내 — 테스트가 풀어 줄 때까지 붙잡는다
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            respond(exchange, "{\"ok\":true}");
        });
        skinStub.start();

        productStub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        productStub.setExecutor(Executors.newCachedThreadPool());
        productStub.createContext("/", exchange -> {
            try {
                Thread.sleep(1_500); // read-timeout(500ms)보다 늦게 답한다
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            respond(exchange, "{\"late\":true}");
        });
        productStub.start();
    }

    @AfterAll
    static void stopStubs() {
        releaseAnalysis.countDown();
        skinStub.stop(0);
        productStub.stop(0);
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("GATEWAY_SKIN_URI", () -> "http://127.0.0.1:" + skinStub.getAddress().getPort());
        registry.add("GATEWAY_PRODUCT_URI", () -> "http://127.0.0.1:" + productStub.getAddress().getPort());
        registry.add("GATEWAY_CONCURRENCY_SKIN_SYNC", () -> "1");
        registry.add("spring.http.clients.read-timeout", () -> "500ms");
    }

    @Test
    @DisplayName("★ 경로 상한이 차면 다음 요청은 기다리지 않고 503 + Retry-After, 앞 요청은 끝까지 처리된다")
    void rejectsImmediatelyWhenRouteLimitIsFull() throws Exception {
        // 상한 1 — 첫 요청이 하류에서 붙잡혀 있는 동안 두 번째를 보낸다
        CompletableFuture<HttpResponse<String>> first =
                client.sendAsync(post("/api/v1/skin/guest-analyze"), HttpResponse.BodyHandlers.ofString());
        assertThat(analysisArrived.await(5, TimeUnit.SECONDS)).as("첫 요청이 하류에 도착").isTrue();

        long started = System.nanoTime();
        HttpResponse<String> second = client.send(post("/api/v1/skin/guest-analyze"), HttpResponse.BodyHandlers.ofString());
        long tookMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);

        assertThat(second.statusCode()).isEqualTo(503);
        assertThat(second.headers().firstValue("Retry-After")).hasValue("1");
        assertThat(second.body()).contains("\"code\":\"TOO_BUSY\"");
        assertThat(tookMs).as("줄 서지 않고 바로 거절").isLessThan(1_000);

        releaseAnalysis.countDown();
        assertThat(first.get(10, TimeUnit.SECONDS).statusCode()).isEqualTo(200);
    }

    @Test
    @DisplayName("다른 경로는 skin 상한과 따로 센다 — 분석이 막혀도 조회는 상한에 걸리지 않는다")
    void otherRoutesHaveTheirOwnBudget() throws Exception {
        HttpResponse<String> home = client.send(get("/api/v1/home"), HttpResponse.BodyHandlers.ofString());
        assertThat(home.statusCode()).isNotEqualTo(503);
        assertThat(home.body()).doesNotContain("TOO_BUSY");
    }

    @Test
    @DisplayName("★ 하류가 read-timeout 보다 늦으면 504(GATEWAY_TIMEOUT) — 503 과 구분된다")
    void slowDownstreamIsGatewayTimeout() throws Exception {
        HttpResponse<String> res = client.send(get("/api/v1/home"), HttpResponse.BodyHandlers.ofString());

        assertThat(res.statusCode()).isEqualTo(504);
        assertThat(res.body()).contains("\"code\":\"GATEWAY_TIMEOUT\"");
    }

    private HttpRequest get(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + gatewayPort + path))
                .timeout(Duration.ofSeconds(10)).GET().build();
    }

    private HttpRequest post(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + gatewayPort + path))
                .timeout(Duration.ofSeconds(15)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{}")).build();
    }

    private static void respond(com.sun.net.httpserver.HttpExchange exchange, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().put("Content-Type", List.of("application/json"));
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
