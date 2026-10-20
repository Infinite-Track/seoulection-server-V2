package com.seoulection.gateway;

import com.seoulection.configuration.security.AuthenticationHeaders;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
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
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 회원 분석 SSE({@code /api/v1/skin/analysis-requests/{id}/events})가 게이트웨이를 지나 <b>끝까지</b> 전달되는지 본다.
 *
 * <p>2026-10-21 EKS 에서 이 경로는 게이트웨이를 거치면 응답이 끝나지 않았다. 원인은 skin 쪽(SSE 완료의 ASYNC
 * 디스패치에서 신원이 사라짐)이었고, 여기서는 게이트웨이가 <b>제대로 끝나는 하류 SSE 를 그대로 흘려보내는지</b>를
 * 실제 Tomcat·실제 하류 서버로 확인한다 — 접속 즉시 끝나는 경우와, 한참 뒤에 이벤트가 오고 끝나는 경우.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
// 인증된 요청이 취소·세대 조회까지 간다(T038o).
@Import(TestcontainersConfiguration.class)
class GatewaySseProxyTest {

    private static final String EVENTS_PATH = "/api/v1/skin/analysis-requests/%s/events";
    private static final String EVENT = "event:skin.analysis.completed\nid:%s\ndata:{\"status\":\"FAILED\"}\n\n";
    /** 진행 중이던 요청이 완료되기까지 하류가 기다리는 시간. */
    private static final long LATE_EVENT_MILLIS = 1500;
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private static HttpServer skinStub;
    /** 요청 ID → 하류가 받은 신원 헤더(userId). */
    private static final Map<String, String> receivedUserId = new ConcurrentHashMap<>();

    @LocalServerPort
    int gatewayPort;

    @Value("${jwt.secret}")
    String secret;

    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeAll
    static void startSkinStub() throws IOException {
        skinStub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        skinStub.createContext("/api/v1/skin/analysis-requests/", GatewaySseProxyTest::streamEvents);
        // 느린 요청이 다른 요청을 막지 않게 요청마다 스레드를 준다.
        skinStub.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        skinStub.start();
    }

    @AfterAll
    static void stopSkinStub() {
        skinStub.stop(0);
    }

    @DynamicPropertySource
    static void routes(DynamicPropertyRegistry registry) {
        registry.add("GATEWAY_SKIN_URI", () -> "http://127.0.0.1:" + skinStub.getAddress().getPort());
    }

    /** skin 의 SseEmitter 처럼 chunked 로 헤더를 먼저 보내고, 이벤트 하나를 쓴 뒤 닫는다. 요청 ID 가 late- 면 늦게 쓴다. */
    private static void streamEvents(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        String requestId = path.split("/")[5];
        String userId = exchange.getRequestHeaders().getFirst(AuthenticationHeaders.USER_ID);
        if (userId != null) receivedUserId.put(requestId, userId);

        exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
        exchange.sendResponseHeaders(200, 0); // 0 = chunked
        try (OutputStream body = exchange.getResponseBody()) {
            body.flush();
            if (requestId.startsWith("late-")) {
                try {
                    Thread.sleep(LATE_EVENT_MILLIS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            body.write(EVENT.formatted(requestId).getBytes(StandardCharsets.UTF_8));
        }
    }

    @Test
    @DisplayName("★ 이미 끝난 요청 — 완료 이벤트를 받고 연결이 닫힌다(신원 헤더도 하류로 간다)")
    void finishedStream_isRelayedAndClosed() throws Exception {
        HttpResponse<String> response = send("done-1");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                type -> assertThat(type).startsWith("text/event-stream"));
        assertThat(response.body()).isEqualTo(EVENT.formatted("done-1"));
        assertThat(receivedUserId.get("done-1")).isEqualTo(String.valueOf(TestTokens.USER_ID));
    }

    @Test
    @DisplayName("★ 진행 중인 요청 — 늦게 온 완료 이벤트까지 받고 연결이 닫힌다")
    void lateEvent_isRelayedAndClosed() throws Exception {
        long started = System.nanoTime();

        HttpResponse<String> response = send("late-1");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(EVENT.formatted("late-1"));
        assertThat(Duration.ofNanos(System.nanoTime() - started)).isGreaterThanOrEqualTo(Duration.ofMillis(LATE_EVENT_MILLIS));
    }

    @Test
    @DisplayName("토큰 없이 붙으면 게이트웨이가 401 로 막는다 — 하류에 닿지 않는다")
    void anonymous_isRejected() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(eventsUri("anon-1"))
                .header("Accept", "text/event-stream")
                .GET().build();

        HttpResponse<String> response = http.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(receivedUserId).doesNotContainKey("anon-1");
    }

    /** 본문이 끝나야 돌아온다 — 응답이 닫히지 않으면(2026-10-21 증상) TimeoutException 으로 실패한다. */
    private HttpResponse<String> send(String requestId) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(eventsUri(requestId))
                .header("Accept", "text/event-stream")
                .header("Authorization", "Bearer " + TestTokens.valid(secret))
                .GET().build();
        return http.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
    }

    private URI eventsUri(String requestId) {
        return URI.create("http://127.0.0.1:" + gatewayPort + EVENTS_PATH.formatted(requestId));
    }
}
