package com.seoulection.notification.infrastructure.push.fcm;

import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.seoulection.notification.application.port.PushSender.Result;
import com.seoulection.notification.domain.entity.DevicePlatform;
import com.seoulection.notification.domain.entity.DeviceRegistration;
import com.seoulection.notification.domain.entity.Notification;
import com.seoulection.notification.domain.entity.NotificationTargetType;
import com.seoulection.notification.domain.entity.NotificationType;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * FCM 발송기가 <b>실제 HTTP 계약</b>대로 동작하는지 본다 — 스텁 서버가 Google 토큰 서버와 FCM 을 흉내 낸다.
 *
 * <p>왜 따로 두나: 알림 로직 테스트({@code NewProductNotifierTest})는 {@code PushSender} 를 스텁하므로
 * 서명·토큰 캐시·오류 분류가 틀려도 통과한다. 스프링 컨텍스트 없이 어댑터를 직접 만든다.
 *
 * <p>🔴 이 테스트의 무게중심은 "해제하면 <b>안 되는</b> 실패"다. {@code TOKEN_INVALID} 는 되돌릴 수 없는 판정이라
 * 잘못 내리면 전 사용자의 기기가 해제된다.
 */
class FcmPushSenderContractTest {

    private static final String SEND_PATH = "/v1/projects/" + FakeServiceAccount.PROJECT_ID + "/messages:send";
    private static final ObjectMapper JSON = new ObjectMapper();

    private static final DeviceRegistration DEVICE =
            new DeviceRegistration(7L, 1L, "device-token-abc", DevicePlatform.ANDROID, null);
    private static final Notification NOTIFICATION = new Notification(
            42L, 1L, NotificationType.NEW_PRODUCTS, "new-products:2026-09-15T00:00:00Z",
            "새 상품 3개가 등록됐어요", "라운드랩 독도 토너 외 2개",
            NotificationTargetType.PRODUCT_LIST, null, Instant.parse("2026-09-15T00:00:00Z"), null);

    @TempDir
    Path tempDir;

    private HttpServer server;
    private KeyPair keyPair;
    private MutableClock clock;

    /** 토큰 서버가 받은 form 본문들. 호출마다 access-1, access-2 … 를 준다. */
    private final List<Map<String, String>> tokenRequests = new CopyOnWriteArrayList<>();
    private volatile StubResponse tokenResponse;
    private final AtomicInteger issued = new AtomicInteger();

    /** FCM 이 받은 요청들. 응답은 큐에서 하나씩 꺼내고, 비면 200. */
    private final List<CapturedSend> sends = new CopyOnWriteArrayList<>();
    private final ConcurrentLinkedDeque<StubResponse> sendResponses = new ConcurrentLinkedDeque<>();
    private volatile Duration sendDelay = Duration.ZERO;

    @BeforeEach
    void startStub() throws IOException {
        keyPair = FakeServiceAccount.generateKeyPair();
        clock = new MutableClock(Instant.parse("2026-09-15T00:00:00Z"));
        tokenResponse = null;

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        // 타임아웃 테스트에서 지연 응답이 다른 요청을 막지 않게 한다.
        server.setExecutor(Executors.newCachedThreadPool());
        server.createContext("/token", exchange -> {
            tokenRequests.add(parseForm(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
            StubResponse stub = tokenResponse != null ? tokenResponse
                    : new StubResponse(200, """
                    {"access_token":"access-%d","expires_in":3599,"token_type":"Bearer"}
                    """.formatted(issued.incrementAndGet()));
            respond(exchange, stub);
        });
        server.createContext(SEND_PATH, exchange -> {
            sends.add(new CapturedSend(
                    exchange.getRequestHeaders().getFirst("Authorization"),
                    new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
            sleep(sendDelay);
            StubResponse stub = sendResponses.pollFirst();
            respond(exchange, stub != null ? stub
                    : new StubResponse(200, "{\"name\":\"projects/test-project/messages/1\"}"));
        });
        server.start();
    }

    @AfterEach
    void stopStub() {
        server.stop(0);
    }

    // ── 성공 경로 ────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("발송 성공 — 계약대로 FCM v1 메시지를 만들고 액세스 토큰을 Bearer 로 싣는다")
    void delivers() {
        Result result = newSender().send(DEVICE, NOTIFICATION);

        assertThat(result).isEqualTo(Result.DELIVERED);
        assertThat(sends).hasSize(1);
        assertThat(sends.getFirst().authorization()).isEqualTo("Bearer access-1");

        JsonNode message = JSON.readTree(sends.getFirst().body()).path("message");
        assertThat(message.path("token").asString()).isEqualTo("device-token-abc");
        assertThat(message.path("notification").path("title").asString()).isEqualTo("새 상품 3개가 등록됐어요");
        assertThat(message.path("notification").path("body").asString()).isEqualTo("라운드랩 독도 토너 외 2개");
        JsonNode data = message.path("data");
        assertThat(data.path("notificationId").asString()).isEqualTo("42");
        assertThat(data.path("type").asString()).isEqualTo("NEW_PRODUCTS");
        assertThat(data.path("targetType").asString()).isEqualTo("PRODUCT_LIST");
        // 🔴 FCM data 는 null 값을 거절한다(INVALID_ARGUMENT). 없는 값은 키째 빠져야 한다.
        assertThat(data.has("targetId")).isFalse();
        data.properties().forEach(entry -> assertThat(entry.getValue().isString()).isTrue());
    }

    @Test
    @DisplayName("토큰 요청 — 서비스 계정 개인키로 서명한 JWT 를 JWT Bearer Grant 로 보낸다")
    void signsAssertionWithServiceAccountKey() throws Exception {
        newSender().send(DEVICE, NOTIFICATION);

        assertThat(tokenRequests).hasSize(1);
        Map<String, String> form = tokenRequests.getFirst();
        assertThat(form.get("grant_type")).isEqualTo("urn:ietf:params:oauth:grant-type:jwt-bearer");

        SignedJWT jwt = SignedJWT.parse(form.get("assertion"));
        // 🔴 서명이 짝이 되는 공개키로 검증되는가 — 헤더·클레임만 맞고 서명이 틀리면 Google 이 400 을 준다.
        assertThat(jwt.verify(new RSASSAVerifier((RSAPublicKey) keyPair.getPublic()))).isTrue();
        assertThat(jwt.getHeader().getAlgorithm().getName()).isEqualTo("RS256");
        assertThat(jwt.getHeader().getKeyID()).isEqualTo(FakeServiceAccount.PRIVATE_KEY_ID);

        JWTClaimsSet claims = jwt.getJWTClaimsSet();
        assertThat(claims.getIssuer()).isEqualTo(FakeServiceAccount.CLIENT_EMAIL);
        assertThat(claims.getAudience()).containsExactly(tokenUri());
        assertThat(claims.getStringClaim("scope")).isEqualTo("https://www.googleapis.com/auth/firebase.messaging");
        assertThat(claims.getIssueTime().toInstant()).isEqualTo(clock.instant());
        // Google 은 1시간을 넘는 assertion 을 거절한다.
        assertThat(Duration.between(claims.getIssueTime().toInstant(), claims.getExpirationTime().toInstant()))
                .isEqualTo(Duration.ofHours(1));
    }

    // ── 토큰 캐시 ────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("액세스 토큰 캐시")
    class TokenCache {

        @Test
        @DisplayName("유효한 동안에는 토큰 서버를 다시 부르지 않는다")
        void reusesToken() {
            FcmPushSender sender = newSender();

            sender.send(DEVICE, NOTIFICATION);
            clock.advance(Duration.ofMinutes(50));
            sender.send(DEVICE, NOTIFICATION);

            assertThat(tokenRequests).hasSize(1);
            assertThat(sends).extracting(CapturedSend::authorization).containsOnly("Bearer access-1");
        }

        @Test
        @DisplayName("만료 5분 전부터는 미리 새로 받는다 — 만료 시각에 딱 맞추면 가는 도중 만료된다")
        void refreshesBeforeExpiry() {
            FcmPushSender sender = newSender();

            sender.send(DEVICE, NOTIFICATION);
            clock.advance(Duration.ofSeconds(3599).minus(Duration.ofMinutes(5))); // 정확히 갱신 경계
            sender.send(DEVICE, NOTIFICATION);

            assertThat(tokenRequests).hasSize(2);
            assertThat(sends).extracting(CapturedSend::authorization)
                    .containsExactly("Bearer access-1", "Bearer access-2");
        }

        @Test
        @DisplayName("FCM 이 우리 토큰을 거절하면(401, errorCode 없음) 한 번 재발급해 다시 보낸다")
        void retriesOnceWithFreshToken() {
            sendResponses.add(new StubResponse(401, fcmError(401, "UNAUTHENTICATED", null)));

            Result result = newSender().send(DEVICE, NOTIFICATION);

            assertThat(result).isEqualTo(Result.DELIVERED);
            assertThat(tokenRequests).hasSize(2);
            assertThat(sends).extracting(CapturedSend::authorization)
                    .containsExactly("Bearer access-1", "Bearer access-2");
        }

        @Test
        @DisplayName("재시도는 한 번뿐이다 — 두 번째도 401 이면 일시적 실패로 끝낸다(무한 재시도 금지)")
        void retriesOnlyOnce() {
            sendResponses.add(new StubResponse(401, fcmError(401, "UNAUTHENTICATED", null)));
            sendResponses.add(new StubResponse(401, fcmError(401, "UNAUTHENTICATED", null)));

            Result result = newSender().send(DEVICE, NOTIFICATION);

            assertThat(result).isEqualTo(Result.TEMPORARY_FAILURE);
            assertThat(sends).hasSize(2);
        }
    }

    // ── 오류 분류 ────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("기기 토큰이 죽었다고 판정하는 경우(TOKEN_INVALID)")
    class DeadToken {

        @Test
        @DisplayName("UNREGISTERED — 앱 삭제 등")
        void unregistered() {
            sendResponses.add(new StubResponse(404, fcmError(404, "NOT_FOUND", "UNREGISTERED")));

            assertThat(newSender().send(DEVICE, NOTIFICATION)).isEqualTo(Result.TOKEN_INVALID);
        }

        @Test
        @DisplayName("SENDER_ID_MISMATCH — 다른 Firebase 프로젝트의 토큰")
        void senderIdMismatch() {
            sendResponses.add(new StubResponse(403, fcmError(403, "PERMISSION_DENIED", "SENDER_ID_MISMATCH")));

            assertThat(newSender().send(DEVICE, NOTIFICATION)).isEqualTo(Result.TOKEN_INVALID);
        }
    }

    @Nested
    @DisplayName("🔴 해제하면 안 되는 실패(TEMPORARY_FAILURE) — 잘못 해제하면 전 기기가 날아간다")
    class MustNotRevoke {

        @Test
        @DisplayName("INVALID_ARGUMENT — 토큰 문제인지 우리 페이로드 버그인지 구분할 수 없다")
        void invalidArgument() {
            sendResponses.add(new StubResponse(400, fcmError(400, "INVALID_ARGUMENT", "INVALID_ARGUMENT")));

            assertThat(newSender().send(DEVICE, NOTIFICATION)).isEqualTo(Result.TEMPORARY_FAILURE);
        }

        @Test
        @DisplayName("THIRD_PARTY_AUTH_ERROR — APNs 키 설정 문제. 재발급·재시도도 하지 않는다")
        void thirdPartyAuthError() {
            sendResponses.add(new StubResponse(401, fcmError(401, "UNAUTHENTICATED", "THIRD_PARTY_AUTH_ERROR")));

            assertThat(newSender().send(DEVICE, NOTIFICATION)).isEqualTo(Result.TEMPORARY_FAILURE);
            assertThat(tokenRequests).hasSize(1);
            assertThat(sends).hasSize(1);
        }

        @Test
        @DisplayName("errorCode 없는 404 — project_id 가 틀린 경우. 상태코드만 보고 해제하면 안 된다")
        void notFoundWithoutErrorCode() {
            sendResponses.add(new StubResponse(404, fcmError(404, "NOT_FOUND", null)));

            assertThat(newSender().send(DEVICE, NOTIFICATION)).isEqualTo(Result.TEMPORARY_FAILURE);
        }

        @Test
        @DisplayName("QUOTA_EXCEEDED(429)·UNAVAILABLE(503)·INTERNAL(500)")
        void providerTrouble() {
            sendResponses.add(new StubResponse(429, fcmError(429, "RESOURCE_EXHAUSTED", "QUOTA_EXCEEDED")));
            sendResponses.add(new StubResponse(503, fcmError(503, "UNAVAILABLE", "UNAVAILABLE")));
            sendResponses.add(new StubResponse(500, fcmError(500, "INTERNAL", "INTERNAL")));
            FcmPushSender sender = newSender();

            assertThat(List.of(sender.send(DEVICE, NOTIFICATION), sender.send(DEVICE, NOTIFICATION),
                    sender.send(DEVICE, NOTIFICATION)))
                    .containsOnly(Result.TEMPORARY_FAILURE);
        }

        @Test
        @DisplayName("오류 본문이 JSON 이 아니다(앞단 프록시의 HTML 502) — 파싱 예외로 분류가 무너지지 않는다")
        void nonJsonErrorBody() {
            sendResponses.add(new StubResponse(502, "<html><body>Bad Gateway</body></html>"));

            assertThat(newSender().send(DEVICE, NOTIFICATION)).isEqualTo(Result.TEMPORARY_FAILURE);
        }
    }

    @Nested
    @DisplayName("🔴 예외를 던지지 않는다 — 한 기기의 실패가 다른 발송을 막으면 안 된다(FR-022b)")
    class NeverThrows {

        @Test
        @DisplayName("토큰 서버 장애")
        void tokenServerDown() {
            tokenResponse = new StubResponse(500, "{\"error\":\"internal_failure\"}");

            assertThat(newSender().send(DEVICE, NOTIFICATION)).isEqualTo(Result.TEMPORARY_FAILURE);
            assertThat(sends).isEmpty();
        }

        @Test
        @DisplayName("토큰 서버가 서명을 거절(invalid_grant) — 키가 폐기된 경우")
        void invalidGrant() {
            tokenResponse = new StubResponse(400,
                    "{\"error\":\"invalid_grant\",\"error_description\":\"Invalid JWT Signature.\"}");

            assertThat(newSender().send(DEVICE, NOTIFICATION)).isEqualTo(Result.TEMPORARY_FAILURE);
        }

        @Test
        @DisplayName("FCM 에 연결 불가")
        void connectionRefused() {
            FcmPushSender sender = newSender();
            sender.send(DEVICE, NOTIFICATION); // 토큰을 캐시해 둔 뒤
            server.stop(0);

            assertThat(sender.send(DEVICE, NOTIFICATION)).isEqualTo(Result.TEMPORARY_FAILURE);
        }

        @Test
        @DisplayName("FCM 이 응답하지 않으면 읽기 타임아웃에서 끊는다 — 스케줄러가 멈추지 않는다")
        void readTimeout() {
            FcmPushSender sender = newSender(Duration.ofMillis(300));
            sender.send(DEVICE, NOTIFICATION);
            sendDelay = Duration.ofSeconds(3);

            long started = System.nanoTime();
            Result result = sender.send(DEVICE, NOTIFICATION);

            assertThat(result).isEqualTo(Result.TEMPORARY_FAILURE);
            assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(2));
        }
    }

    // ── 도우미 ─────────────────────────────────────────────────────────────────

    private FcmPushSender newSender() {
        return newSender(Duration.ofSeconds(5));
    }

    /**
     * 🔴 운영과 <b>같은 조립 메서드</b>를 쓴다({@link FcmConfig#assemble}). 다른 점은 시계(가변)와 주소(스텁)뿐이다.
     * 여기서 HTTP 클라이언트를 따로 만들면 401 본문 유실(HttpURLConnection) 같은 버그를 못 잡는다.
     */
    private FcmPushSender newSender(Duration readTimeout) {
        ServiceAccount account = ServiceAccount.load(FakeServiceAccount.write(tempDir, keyPair, tokenUri()));
        return FcmConfig.assemble(account, baseUrl(), Duration.ofSeconds(1), readTimeout, clock);
    }

    private String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private String tokenUri() {
        return baseUrl() + "/token";
    }

    /** FCM v1 오류 본문 모양 그대로. errorCode 가 null 이면 details 를 뺀다. */
    private static String fcmError(int code, String status, String errorCode) {
        String details = errorCode == null ? "" : """
                ,"details":[{"@type":"type.googleapis.com/google.firebase.fcm.v1.FcmError","errorCode":"%s"}]"""
                .formatted(errorCode);
        return """
                {"error":{"code":%d,"message":"stub error","status":"%s"%s}}""".formatted(code, status, details);
    }

    private static Map<String, String> parseForm(String body) {
        return Arrays.stream(body.split("&"))
                .map(pair -> pair.split("=", 2))
                .collect(Collectors.toMap(
                        kv -> URLDecoder.decode(kv[0], StandardCharsets.UTF_8),
                        kv -> kv.length > 1 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8) : ""));
    }

    private static void respond(HttpExchange exchange, StubResponse stub) throws IOException {
        byte[] bytes = stub.body().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type",
                stub.body().startsWith("<") ? "text/html" : "application/json");
        exchange.sendResponseHeaders(stub.status(), bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        }
        exchange.close();
    }

    private static void sleep(Duration duration) {
        if (duration.isZero()) {
            return;
        }
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private record StubResponse(int status, String body) {
    }

    private record CapturedSend(String authorization, String body) {
    }

    /** 토큰 만료·갱신을 실제로 기다리지 않고 검증하기 위한 시계. */
    private static final class MutableClock extends Clock {

        private volatile Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
