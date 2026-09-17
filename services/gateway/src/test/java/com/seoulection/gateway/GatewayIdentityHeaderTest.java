package com.seoulection.gateway;

import com.nimbusds.jwt.SignedJWT;
import com.seoulection.common.security.AuthenticationHeaders;
import com.seoulection.gateway.adapter.in.filter.GatewayIdentityHeaderFilter;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 🔴 <b>신원 헤더 위조 테스트</b>(T038p, SC-019) — 그리고 게이트웨이의 취소·세대 검사(T038o).
 *
 * <p>header 모드 서비스(skin·product·notification)는 {@code X-Seoulection-*} 헤더를 <b>검증 없이 믿는다.</b>
 * 그러므로 이 테스트가 지키는 것은 "하류에 도착한 신원 헤더는 오직 게이트웨이가 만든 것이다" 하나다.
 *
 * <p>⚠️ <b>정상 요청 테스트로는 절대 안 잡힌다.</b> 제거 로직을 통째로 빼도 정상 요청은 멀쩡히 동작한다.
 * 그래서 공격 요청을 보내고, 하류 <b>스텁이 실제로 받은 헤더</b>를 본다(게이트웨이의 응답이 아니라).
 *
 * <p>⚠️ 모든 라우트를 스텁 하나로 보낸다 — 어느 서비스로 가든 제거·주입은 같아야 한다(라우트별 설정이 아니라 필터 하나다).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class GatewayIdentityHeaderTest {

    private static final String PUBLIC_PATH = "/api/v1/home";
    private static final String PROTECTED_PATH = "/api/v1/notifications";

    private static HttpServer downstream;
    /** 경로 → 하류가 마지막으로 받은 요청 헤더. */
    private static final Map<String, Headers> received = new ConcurrentHashMap<>();

    @LocalServerPort
    int gatewayPort;

    @Value("${jwt.secret}")
    String secret;

    @Autowired
    StringRedisTemplate redis;

    @BeforeAll
    static void startDownstream() throws IOException {
        downstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        downstream.createContext("/", exchange -> {
            received.put(exchange.getRequestURI().getPath(), exchange.getRequestHeaders());
            byte[] body = "{\"success\":true}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        downstream.start();
    }

    @AfterAll
    static void stopDownstream() {
        downstream.stop(0);
    }

    @DynamicPropertySource
    static void routesToStub(DynamicPropertyRegistry registry) {
        // ⚠️ 셸에 export 된 값이 이기지 않도록 라우트 변수를 전부 덮는다(GatewayErrorFormatTest 와 같은 이유).
        for (String key : new String[] {"GATEWAY_IDENTITY_URI", "GATEWAY_MONOLITH_URI",
                "GATEWAY_SKIN_URI", "GATEWAY_PRODUCT_URI", "GATEWAY_RECOMMENDATION_URI",
                "GATEWAY_NOTIFICATION_URI"}) {
            registry.add(key, () -> "http://127.0.0.1:" + downstream.getAddress().getPort());
        }
    }

    @BeforeEach
    void clearReceived() {
        received.clear();
    }

    @AfterEach
    void clearTokenState() {
        // 세대·블랙리스트는 같은 컨텍스트의 다른 테스트로 번진다 — 매번 지운다.
        redis.delete("user:" + TestTokens.USER_ID + ":tokenGen");
    }

    @Test
    @DisplayName("🔴 토큰 없이 보낸 위조 신원 헤더는 하류에 하나도 도착하지 않는다")
    void forgedHeadersWithoutTokenAreStripped() {
        var response = call(PUBLIC_PATH, h -> {
            h.set(AuthenticationHeaders.USER_ID, "999");
            h.set(AuthenticationHeaders.TOKEN_ID, "forged-jti");
            h.set(AuthenticationHeaders.TOKEN_EXPIRES_AT, "9999999999");
        });

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(received).containsKey(PUBLIC_PATH); // 🔴 도달은 했다 — 막혀서 안 온 게 아니다
        assertThat(identityHeaderNames(received.get(PUBLIC_PATH))).isEmpty();
    }

    @Test
    @DisplayName("🔴 유효 토큰과 함께 보낸 위조 헤더는 게이트웨이 값으로 대체된다 — 위조 값은 살아남지 않는다")
    void forgedHeadersWithValidTokenAreReplacedByVerifiedIdentity() throws Exception {
        String jti = UUID.randomUUID().toString();
        String token = TestTokens.valid(secret, jti);
        long exp = SignedJWT.parse(token).getJWTClaimsSet().getExpirationTime().toInstant().getEpochSecond();

        var response = call(PROTECTED_PATH, h -> {
            h.setBearerAuth(token);
            h.set(AuthenticationHeaders.USER_ID, "999");
            h.set(AuthenticationHeaders.TOKEN_ID, "forged-jti");
        });

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        Headers headers = received.get(PROTECTED_PATH);
        // 값이 정확히 하나씩이어야 한다 — 위조 값이 두 번째 값으로 남아도 하류가 어느 걸 읽을지 모른다.
        assertThat(headers.get(AuthenticationHeaders.USER_ID)).containsExactly(String.valueOf(TestTokens.USER_ID));
        assertThat(headers.get(AuthenticationHeaders.TOKEN_ID)).containsExactly(jti);
        assertThat(headers.get(AuthenticationHeaders.TOKEN_EXPIRES_AT)).containsExactly(String.valueOf(exp));
        // ⚠️ 원본 토큰도 그대로 넘어가야 한다 — skin 의 RestConsentGate 가 이걸 identity 에 전달한다.
        assertThat(headers.getFirst(HttpHeaders.AUTHORIZATION)).isEqualTo("Bearer " + token);
    }

    @Test
    @DisplayName("🔴 대소문자 변형·중복 값·모르는 신원 헤더도 전부 제거된다 — 접두사로 지운다")
    void variantsOfIdentityHeadersAreStripped() {
        call(PUBLIC_PATH, h -> {
            h.add("x-seoulection-user-id", "999");
            h.add("X-SEOULECTION-USER-ID", "998");
            h.add(AuthenticationHeaders.TOKEN_ID, "a");
            h.add(AuthenticationHeaders.TOKEN_ID, "b");
            // 아직 없는 헤더라도 접두사가 같으면 신원 헤더다 — 나중에 생기면 그대로 위조 경로가 된다.
            h.add("X-Seoulection-Role", "ADMIN");
        });

        assertThat(received).containsKey(PUBLIC_PATH);
        assertThat(identityHeaderNames(received.get(PUBLIC_PATH))).isEmpty();
    }

    @Test
    @DisplayName("🔴 로그아웃(블랙리스트)된 토큰은 게이트웨이에서 401 — 하류에 닿지 않는다")
    void revokedTokenIsRejectedAtGateway() {
        String jti = UUID.randomUUID().toString();
        redis.opsForValue().set("blacklist:" + jti, "1", Duration.ofMinutes(5));

        var response = call(PROTECTED_PATH, h -> h.setBearerAuth(TestTokens.valid(secret, jti)));

        assertThat(response.getStatusCode().value()).isEqualTo(401);
        assertThat(response.getBody()).contains("\"code\":\"UNAUTHENTICATED\"");
        // 🔴 핵심: header 모드 서비스는 토큰을 안 보므로, 여기서 새면 아무도 막지 않는다.
        assertThat(received).doesNotContainKey(PROTECTED_PATH);
    }

    @Test
    @DisplayName("🔴 옛 세대 토큰(비밀번호 변경·승격 뒤)은 게이트웨이에서 401 — 하류에 닿지 않는다")
    void oldGenerationTokenIsRejectedAtGateway() {
        String token = TestTokens.valid(secret); // gen=0 으로 발급
        redis.opsForValue().increment("user:" + TestTokens.USER_ID + ":tokenGen"); // 현재 세대 → 1

        var response = call(PROTECTED_PATH, h -> h.setBearerAuth(token));

        assertThat(response.getStatusCode().value()).isEqualTo(401);
        assertThat(received).doesNotContainKey(PROTECTED_PATH);
    }

    private ResponseEntity<String> call(String path, Consumer<HttpHeaders> headers) {
        return RestClient.create().get()
                .uri("http://127.0.0.1:" + gatewayPort + path)
                .headers(headers)
                .retrieve()
                .onStatus(status -> true, (request, response) -> { }) // 4xx 도 예외 없이 받아 상태를 본다
                .toEntity(String.class);
    }

    private static java.util.List<String> identityHeaderNames(Headers headers) {
        return headers.keySet().stream()
                .filter(GatewayIdentityHeaderFilter::isIdentityHeader)
                .toList();
    }
}
