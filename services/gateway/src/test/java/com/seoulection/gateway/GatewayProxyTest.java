package com.seoulection.gateway;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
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
    private static HttpServer notificationStub;
    private static final List<String> identityHits = new ArrayList<>();
    private static final List<String> monolithHits = new ArrayList<>();
    private static final List<String> notificationHits = new ArrayList<>();

    @LocalServerPort
    int gatewayPort;

    @Value("${jwt.secret}")
    String secret;

    @BeforeAll
    static void startStubs() throws IOException {
        identityStub = stub(identityHits, "identity");
        monolithStub = stub(monolithHits, "monolith");
        notificationStub = stub(notificationHits, "notification");
    }

    @AfterAll
    static void stopStubs() {
        identityStub.stop(0);
        monolithStub.stop(0);
        notificationStub.stop(0);
    }

    @DynamicPropertySource
    static void routes(DynamicPropertyRegistry registry) {
        // ⚠️ @TestConfiguration 안에 두면 적용되지 않는다 — 테스트 클래스에서만 발견된다(#34).
        registry.add("GATEWAY_IDENTITY_URI",
                () -> "http://127.0.0.1:" + identityStub.getAddress().getPort());
        registry.add("GATEWAY_MONOLITH_URI",
                () -> "http://127.0.0.1:" + monolithStub.getAddress().getPort());
        // ⚠️ 알림은 MONOLITH 폴백이 없다 — 여기서 안 주면 기본값(localhost:8187)으로 간다.
        registry.add("GATEWAY_NOTIFICATION_URI",
                () -> "http://127.0.0.1:" + notificationStub.getAddress().getPort());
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
    @DisplayName("🔴 알림 경로는 유효 토큰이면 notification 서비스에 도달한다 — 모놀리스·identity 로 새지 않는다")
    void notificationPathsReachNotificationService() throws Exception {
        // 보호 경로라 토큰이 필요하다. 게이트웨이는 서명·만료만 보므로 sub·exp 만 있으면 된다.
        String bearer = "Bearer " + validToken();
        get("/api/v1/notifications", bearer);
        get("/api/v1/notifications/devices", bearer);

        assertThat(notificationHits)
                .contains("/api/v1/notifications", "/api/v1/notifications/devices");
        assertThat(monolithHits).doesNotContain("/api/v1/notifications", "/api/v1/notifications/devices");
        assertThat(identityHits).doesNotContain("/api/v1/notifications", "/api/v1/notifications/devices");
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
        get(path, null);
    }

    private void get(String path, String authorization) {
        try {
            RestClient.create().get()
                    .uri("http://127.0.0.1:" + gatewayPort + path)
                    .headers(h -> {
                        if (authorization != null) {
                            h.set(HttpHeaders.AUTHORIZATION, authorization);
                        }
                    })
                    .retrieve().toBodilessEntity();
        } catch (RuntimeException ignored) {
            // 상태코드는 여기서 보지 않는다 — "하류에 닿았는가"만이 관심사다.
        }
    }

    /** 게이트웨이와 같은 시크릿으로 HS256 서명한, 10분 뒤 만료되는 토큰. */
    private String validToken() throws Exception {
        var claims = new JWTClaimsSet.Builder()
                .subject("1")
                .issueTime(new Date())
                .expirationTime(Date.from(Instant.now().plusSeconds(600)))
                .build();
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
        return jwt.serialize();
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
