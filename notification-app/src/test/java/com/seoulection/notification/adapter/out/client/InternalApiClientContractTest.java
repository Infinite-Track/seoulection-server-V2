package com.seoulection.notification.adapter.out.client;

import com.seoulection.notification.application.port.out.NewProductFeed.NewProduct;
import com.seoulection.notification.application.port.out.NewProductFeed.NewProductBatch;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 내부 API 클라이언트가 <b>실제 JSON 계약</b>을 읽는지 본다({@code contracts/notification-feeds.md}).
 *
 * <p>왜 따로 두나: 알림 로직 테스트는 포트를 스텁하므로 <b>JSON 필드명·타입이 어긋나도 통과한다.</b>
 * 여기서는 진짜 HTTP 서버가 계약의 JSON 을 그대로 내려주고, 어댑터가 그걸 포트 타입으로 옮기는지 확인한다.
 * 스프링 컨텍스트가 필요 없다 — 어댑터를 직접 만든다.
 */
class InternalApiClientContractTest {

    private static final String SERVICE_KEY = "contract-test-service-key";

    private HttpServer server;
    private final List<String> requestedQueries = new CopyOnWriteArrayList<>();
    /** 스텁이 받은 X-Service-Key — product·identity 의 ServiceKeyFilter 가 요구하는 헤더가 실제로 나가는지 본다. */
    private final List<String> receivedServiceKeys = new CopyOnWriteArrayList<>();
    private volatile int status = 200;
    private volatile String body = "";

    @BeforeEach
    void startStub() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requestedQueries.add(exchange.getRequestURI().getPath() + "?" + exchange.getRequestURI().getRawQuery());
            String key = exchange.getRequestHeaders().getFirst("X-Service-Key");
            receivedServiceKeys.add(key == null ? "<none>" : key);
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
            }
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopStub() {
        server.stop(0);
    }

    private String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private RestNewProductFeed feed() {
        return new RestNewProductFeed(baseUrl(), Duration.ofSeconds(2), SERVICE_KEY);
    }

    private RestNotificationAudience audience() {
        return new RestNotificationAudience(baseUrl(), Duration.ofSeconds(2), SERVICE_KEY);
    }

    // ── product → notification ────────────────────────────────────────────────

    @Test
    @DisplayName("★ 계약 JSON 을 그대로 읽는다 — productId 는 문자열, asin·brand 는 null 가능, 모르는 필드는 무시")
    void feed_parsesContractJson() {
        body = """
                {
                  "totalCount": 3,
                  "until": "2026-09-11T07:00:00.123456Z",
                  "items": [
                    { "productId": "1", "asin": "B0GYRJ6VG6", "name": "세럼", "brand": null,
                      "createdAt": "2026-09-11T07:00:00.123456Z", "someNewField": 42 },
                    { "productId": "2", "asin": null, "name": "크림", "brand": "브랜드",
                      "createdAt": "2026-09-11T07:00:00.123456Z" }
                  ],
                  "anotherNewField": "상대가 필드를 추가해도 깨지지 않는다"
                }""";

        NewProductBatch batch = feed().createdAfter(Instant.parse("2026-09-11T06:00:00Z"), 1);

        assertThat(batch.totalCount()).isEqualTo(3);
        assertThat(batch.until()).isEqualTo(Instant.parse("2026-09-11T07:00:00.123456Z"));
        assertThat(batch.items()).containsExactly(
                new NewProduct("1", "B0GYRJ6VG6", "세럼", null, Instant.parse("2026-09-11T07:00:00.123456Z")),
                // asin 은 null 일 수 있다(계약 개정 — 키가 아니다)
                new NewProduct("2", null, "크림", "브랜드", Instant.parse("2026-09-11T07:00:00.123456Z")));
    }

    @Test
    @DisplayName("since 는 Z 표기 ISO-8601 로, limit 과 함께 계약 경로로 보낸다")
    void feed_sendsSinceAsIsoInstant() {
        body = """
                {"totalCount":0,"until":"1970-01-01T00:00:00Z","items":[]}""";

        feed().createdAfter(Instant.EPOCH, 1);
        feed().createdAfter(Instant.parse("2026-09-11T07:00:00.123456Z"), 1);

        assertThat(requestedQueries).hasSize(2);
        assertThat(URLDecoder.decode(requestedQueries.get(0), StandardCharsets.UTF_8))
                .isEqualTo("/internal/v1/products/created-after?since=1970-01-01T00:00:00Z&limit=1");
        assertThat(URLDecoder.decode(requestedQueries.get(1), StandardCharsets.UTF_8))
                .isEqualTo("/internal/v1/products/created-after?since=2026-09-11T07:00:00.123456Z&limit=1");
        // ⚠️ '+' 가 섞이면 쿼리스트링에서 공백으로 풀린다 — Instant.toString() 은 늘 Z 라 없어야 한다.
        assertThat(requestedQueries).noneMatch(q -> q.contains("+"));
    }

    @Test
    @DisplayName("🔴 신상품 피드 조회에 서비스 키를 싣는다 — 없으면 product 가 403 을 준다(ServiceKeyFilter)")
    void feed_sendsServiceKey() {
        body = """
                {"totalCount":0,"until":"1970-01-01T00:00:00Z","items":[]}""";

        feed().createdAfter(Instant.EPOCH, 1);

        assertThat(receivedServiceKeys).containsExactly(SERVICE_KEY);
    }

    @Test
    @DisplayName("🔴 5xx·4xx 는 예외다 — 빈 결과로 뭉개면 체크포인트가 전진해 그 구간이 영영 안 알려진다")
    void feed_errorStatus_throws() {
        status = 503;
        body = """
                {"success":false,"data":null,"error":{"code":"INTERNAL_ERROR","message":"x"}}""";
        assertThatThrownBy(() -> feed().createdAfter(Instant.EPOCH, 1)).isInstanceOf(RuntimeException.class);

        status = 400;
        body = """
                {"success":false,"data":null,"error":{"code":"INVALID_PRODUCT_QUERY","message":"x"}}""";
        assertThatThrownBy(() -> feed().createdAfter(Instant.EPOCH, 1)).isInstanceOf(RuntimeException.class);
    }

    @Test
    @DisplayName("🔴 계약에 어긋난 200 은 예외다 — until·totalCount 누락, 개수는 있는데 상품이 없음")
    void feed_contractViolation_throws() {
        body = """
                {"totalCount":2,"items":[]}""";                                   // until 없음
        assertThatThrownBy(() -> feed().createdAfter(Instant.EPOCH, 1)).isInstanceOf(IllegalArgumentException.class);

        body = """
                {"until":"2026-09-11T07:00:00Z","items":[]}""";                   // totalCount 없음 → 0 으로 뭉개지 않는다
        assertThatThrownBy(() -> feed().createdAfter(Instant.EPOCH, 1)).isInstanceOf(IllegalArgumentException.class);

        body = """
                {"totalCount":2,"until":"2026-09-11T07:00:00Z","items":[]}""";    // 문구를 만들 상품이 없다
        assertThatThrownBy(() -> feed().createdAfter(Instant.EPOCH, 1)).isInstanceOf(IllegalArgumentException.class);
    }

    // ── identity → notification ───────────────────────────────────────────────

    @Test
    @DisplayName("수신 대상은 감싸지 않은 userId 배열이다 — [1, 5, 9]")
    void audience_parsesRawArray() {
        body = "[1, 5, 9]";

        assertThat(audience().notifiableUserIds()).containsExactly(1L, 5L, 9L);
        assertThat(requestedQueries.getFirst()).startsWith("/internal/v1/users/notifiable");
    }

    @Test
    @DisplayName("🔴 수신 대상 조회에 서비스 키를 싣는다 — 없으면 identity 가 403 을 준다(ServiceKeyFilter)")
    void audience_sendsServiceKey() {
        body = "[]";

        audience().notifiableUserIds();

        assertThat(receivedServiceKeys).containsExactly(SERVICE_KEY);
    }

    @Test
    @DisplayName("identity 가 403(키 불일치)을 주면 예외다 — '대상 없음'(빈 목록)으로 뭉개면 알림이 조용히 멈춘다")
    void audience_forbiddenIsFailure() {
        status = 403;
        body = """
                {"success":false,"data":null,"error":{"code":"ACCESS_DENIED","message":"The requested resource is unavailable."}}""";

        assertThatThrownBy(() -> audience().notifiableUserIds()).isInstanceOf(RuntimeException.class);
    }

    @Test
    @DisplayName("[] 는 '아무도 동의 안 함'이다 — 정상 응답")
    void audience_emptyArray_isEmpty() {
        body = "[]";

        assertThat(audience().notifiableUserIds()).isEmpty();
    }

    @Test
    @DisplayName("🔴 identity 오류는 예외다 — '물어보지 못함'을 '대상 없음'으로 뭉개지 않는다")
    void audience_errorStatus_throws() {
        status = 500;
        body = """
                {"success":false,"data":null,"error":{"code":"INTERNAL_ERROR","message":"x"}}""";

        assertThatThrownBy(() -> audience().notifiableUserIds()).isInstanceOf(RuntimeException.class);
    }

    @Test
    @DisplayName("🔴 연결 자체가 안 되면 예외다(타임아웃·거부)")
    void unreachable_throws() throws IOException {
        int closedPort;
        try (var socket = new java.net.ServerSocket(0)) {
            closedPort = socket.getLocalPort();   // 잡았다 바로 놓은 포트 — 아무도 듣지 않는다
        }
        String nowhere = "http://127.0.0.1:" + closedPort;

        assertThatThrownBy(() -> new RestNotificationAudience(nowhere, Duration.ofSeconds(1), SERVICE_KEY).notifiableUserIds())
                .isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> new RestNewProductFeed(nowhere, Duration.ofSeconds(1), SERVICE_KEY).createdAfter(Instant.EPOCH, 1))
                .isInstanceOf(RuntimeException.class);
    }
}
