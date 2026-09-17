package com.seoulection.skin.infrastructure.consent;

import com.seoulection.skin.domain.exception.ConsentNotSatisfiedException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * skin → identity 동의 확인이 <b>실제 HTTP 계약</b>대로 나가고 읽히는지 본다(contracts/internal-consent.md).
 *
 * <p>진짜 HTTP 서버(스텁)가 identity 의 응답을 흉내 낸다. 스프링 컨텍스트 없이 어댑터를 직접 만든다.
 * 핵심은 "동의 안 함"({@code missing})과 "확인 불가"({@code unavailable})가 <b>뭉개지지 않는가</b>다.
 */
class RestConsentGateContractTest {

    private static final String SERVICE_KEY = "contract-test-service-key";

    private HttpServer server;
    private final List<String> requestedPaths = new CopyOnWriteArrayList<>();
    private final List<String> receivedServiceKeys = new CopyOnWriteArrayList<>();
    private final List<String> receivedAuthorizations = new CopyOnWriteArrayList<>();
    private volatile int status = 200;
    private volatile String body = "";
    private volatile long delayMillis = 0;

    @BeforeEach
    void startStub() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requestedPaths.add(exchange.getRequestURI().getPath());
            String key = exchange.getRequestHeaders().getFirst("X-Service-Key");
            receivedServiceKeys.add(key == null ? "<none>" : key);
            String auth = exchange.getRequestHeaders().getFirst("Authorization");
            receivedAuthorizations.add(auth == null ? "<none>" : auth);
            if (delayMillis > 0) {
                try {
                    Thread.sleep(delayMillis);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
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

    private RestConsentGate gate(Duration timeout) {
        return new RestConsentGate("http://127.0.0.1:" + server.getAddress().getPort(), timeout, SERVICE_KEY);
    }

    private RestConsentGate gate() {
        return gate(Duration.ofSeconds(2));
    }

    @Test
    @DisplayName("★ 내부 API 경로·서비스 키로 부르고, 사용자 토큰(Authorization)은 보내지 않는다")
    void callsInternalApiWithServiceKey_withoutUserToken() {
        body = "{\"allRequiredForSkinAnalysis\":true}";

        gate().requireSkinAnalysisConsents(42L);

        assertThat(requestedPaths).containsExactly("/internal/v1/users/42/consents/skin-analysis");
        assertThat(receivedServiceKeys).containsExactly(SERVICE_KEY);
        assertThat(receivedAuthorizations).containsExactly("<none>");
    }

    @Test
    @DisplayName("true 면 통과한다")
    void consented_passes() {
        body = "{\"allRequiredForSkinAnalysis\":true}";

        assertThatCode(() -> gate().requireSkinAnalysisConsents(1L)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("🔴 false 면 '동의 필요'(missing) — 확인 불가와 구분된다")
    void notConsented_isMissing() {
        body = "{\"allRequiredForSkinAnalysis\":false}";

        assertThatThrownBy(() -> gate().requireSkinAnalysisConsents(1L))
                .isInstanceOfSatisfying(ConsentNotSatisfiedException.class,
                        e -> assertThat(e.isUnavailable()).isFalse());
    }

    @Test
    @DisplayName("🔴 서비스 키 불일치(403)는 '확인 불가'(unavailable)다 — '동의 필요'로 안내되면 사용자가 동의만 반복한다")
    void forbidden_isUnavailable() {
        status = 403;
        body = "{\"success\":false,\"data\":null,\"error\":{\"code\":\"ACCESS_DENIED\",\"message\":\"x\"}}";

        assertUnavailable();
    }

    @Test
    @DisplayName("identity 5xx 는 unavailable")
    void serverError_isUnavailable() {
        status = 500;
        body = "{\"success\":false,\"data\":null,\"error\":{\"code\":\"INTERNAL_ERROR\",\"message\":\"x\"}}";

        assertUnavailable();
    }

    @Test
    @DisplayName("🔴 필드가 없거나 boolean 이 아니면 unavailable — 계약 위반을 '동의 안 함'이나 통과로 읽지 않는다")
    void malformedBody_isUnavailable() {
        body = "{\"somethingElse\":true}";
        assertUnavailable();

        body = "{\"allRequiredForSkinAnalysis\":\"true\"}";
        assertUnavailable();
    }

    @Test
    @DisplayName("타임아웃은 unavailable — 무한 대기로 skin 스레드를 묶지 않는다")
    void timeout_isUnavailable() {
        delayMillis = 1_500;
        body = "{\"allRequiredForSkinAnalysis\":true}";

        assertThatThrownBy(() -> gate(Duration.ofMillis(300)).requireSkinAnalysisConsents(1L))
                .isInstanceOfSatisfying(ConsentNotSatisfiedException.class,
                        e -> assertThat(e.isUnavailable()).isTrue());
    }

    private void assertUnavailable() {
        assertThatThrownBy(() -> gate().requireSkinAnalysisConsents(1L))
                .isInstanceOfSatisfying(ConsentNotSatisfiedException.class,
                        e -> assertThat(e.isUnavailable()).isTrue());
    }
}
