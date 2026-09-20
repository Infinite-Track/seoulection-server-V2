package com.seoulection.product.infrastructure.recommendation;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * recommendation-app 에 "첫 추천 상품"을 묻는 어댑터. 실제 HTTP 로 본다 — 계약(경로·헤더·본문)과 <b>fail-open</b> 이 핵심이라
 * RestClient 를 mock 하면 정작 보고 싶은 것이 빠진다. JDK 내장 서버를 써서 의존을 늘리지 않는다.
 */
class RestFirstPickProductReaderTest {

    HttpServer server;
    final AtomicInteger calls = new AtomicInteger();
    final AtomicReference<String> seenKey = new AtomicReference<>();
    final AtomicReference<String> seenBody = new AtomicReference<>();
    volatile int status = 200;
    volatile String responseBody = "{\"product_ids\":[\"p1\"]}";
    volatile long delayMillis = 0;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/internal/v1/recommendations/first-picks", exchange -> {
            calls.incrementAndGet();
            seenKey.set(exchange.getRequestHeaders().getFirst("X-Service-Key"));
            seenBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] body = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private RestFirstPickProductReader reader(Duration timeout) {
        return new RestFirstPickProductReader(
                "http://127.0.0.1:" + server.getAddress().getPort(), timeout, "service-key");
    }

    @Test
    @DisplayName("서비스 키와 함께 사용자·상품 목록을 보내고, 돌아온 상품 ID 를 그대로 돌려준다")
    void asksRecommendationAppWithServiceKey() {
        assertThat(reader(Duration.ofSeconds(2)).findFirstPickProductIds(7L, List.of("p1", "p2")))
                .containsExactly("p1");

        assertThat(seenKey.get()).isEqualTo("service-key");
        assertThat(seenBody.get()).contains("\"user_id\":7").contains("\"p1\"").contains("\"p2\"");
    }

    @Test
    @DisplayName("★ 비회원(userId null)이거나 상품이 없으면 아예 부르지 않는다 — 홈 트래픽의 대부분이다")
    void doesNotCallForGuestsOrEmptyLists() {
        var reader = reader(Duration.ofSeconds(2));

        assertThat(reader.findFirstPickProductIds(null, List.of("p1"))).isEmpty();
        assertThat(reader.findFirstPickProductIds(7L, List.of())).isEmpty();
        assertThat(calls.get()).isZero();
    }

    @Test
    @DisplayName("🔴 fail-open: 403(키 불일치)·5xx·계약 위반이어도 예외 없이 빈 집합 — 홈은 추천 표시 없이 뜬다")
    void failsOpenOnErrorResponses() {
        var reader = reader(Duration.ofSeconds(2));

        status = 403;
        assertThat(reader.findFirstPickProductIds(7L, List.of("p1"))).isEmpty();
        status = 503;
        assertThat(reader.findFirstPickProductIds(7L, List.of("p1"))).isEmpty();
        status = 200;
        responseBody = "{\"unexpected\":true}";
        assertThat(reader.findFirstPickProductIds(7L, List.of("p1"))).isEmpty();
    }

    @Test
    @DisplayName("🔴 fail-open: 추천 서버가 타임아웃보다 느리면 기다리지 않고 빈 집합을 돌려준다")
    void failsOpenOnTimeout() {
        delayMillis = 1_500;

        long started = System.nanoTime();
        assertThat(reader(Duration.ofMillis(200)).findFirstPickProductIds(7L, List.of("p1"))).isEmpty();

        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofMillis(1_200));
    }

    @Test
    @DisplayName("🔴 fail-open: 추천 서버가 아예 없어도(연결 거부) 빈 집합이다")
    void failsOpenWhenServerIsDown() {
        var reader = reader(Duration.ofMillis(500));
        server.stop(0);

        assertThat(reader.findFirstPickProductIds(7L, List.of("p1"))).isEmpty();
    }
}
