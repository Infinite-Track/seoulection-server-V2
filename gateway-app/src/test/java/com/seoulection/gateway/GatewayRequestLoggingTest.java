package com.seoulection.gateway;

import com.seoulection.common.logging.RequestLogKeys;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 요청 로그·요청 ID(V1 #75)가 <b>실제 필터체인</b>에서 동작하는지 본다 — V1 {@code RequestLoggingFilterTest} 를 게이트웨이로 옮긴 것.
 *
 * <p>왜 게이트웨이인가: 핵심 단언이 "Security가 거부한 요청에도 남는가"다. V2 에서 외부 요청을 401 로 막는 곳은
 * 게이트웨이이고, 막힌 요청은 하류에 닿지 않으므로 <b>여기 로그가 유일한 기록</b>이다.
 *
 * <p>V1 과 다른 점: 게이트웨이에서는 {@code TraceparentFilter} 가 먼저 돌아 traceparent 가 항상 있으므로,
 * 클라이언트가 X-Request-Id 를 보내지 않으면 요청 ID 는 16자리 새 값이 아니라 <b>trace-id(32 hex)</b>다.
 * 하류 서비스도 전파된 traceparent 에서 같은 값을 고른다(아래 스텁이 그 하류를 흉내 낸다).
 */
@SpringBootTest
@AutoConfigureMockMvc
// 인증된 요청 테스트가 취소·세대 조회까지 간다(T038o).
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class GatewayRequestLoggingTest {

    private static final String REQUEST_ID_HEADER = "X-Request-Id";

    private static HttpServer downstream;
    /** 경로 → 하류가 받은 traceparent·X-Request-Id. */
    private static final Map<String, String> receivedTraceparent = new ConcurrentHashMap<>();
    private static final Map<String, String> receivedRequestId = new ConcurrentHashMap<>();

    @Autowired
    MockMvc mockMvc;

    @Value("${jwt.secret}")
    String secret;

    @BeforeAll
    static void startDownstream() throws IOException {
        downstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        downstream.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            String traceparent = exchange.getRequestHeaders().getFirst("traceparent");
            String requestId = exchange.getRequestHeaders().getFirst(REQUEST_ID_HEADER);
            if (traceparent != null) receivedTraceparent.put(path, traceparent);
            if (requestId != null) receivedRequestId.put(path, requestId);
            // 하류 서비스도 RequestLoggingFilter 를 가지므로 자기 응답에 X-Request-Id 를 붙인다 — 그대로 흉내 낸다.
            String downstreamId = requestId != null ? requestId
                    : traceparent != null ? traceparent.substring(3, 35) : "downstream-own-id";
            exchange.getResponseHeaders().add(REQUEST_ID_HEADER, downstreamId);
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
    static void routes(DynamicPropertyRegistry registry) {
        String uri = "http://127.0.0.1:" + downstream.getAddress().getPort();
        registry.add("GATEWAY_IDENTITY_URI", () -> uri);
        registry.add("GATEWAY_MONOLITH_URI", () -> uri);
        registry.add("GATEWAY_NOTIFICATION_URI", () -> uri);
    }

    @Test
    @DisplayName("★ Security가 401로 거부한 요청도 요청 ID를 받고 한 줄이 남는다")
    void rejectedRequest_isStillLogged(CapturedOutput output) throws Exception {
        String requestId = mockMvc.perform(post("/api/v1/some/future/endpoint"))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getHeader(REQUEST_ID_HEADER);

        assertThat(requestId).matches("[0-9a-f]{32}");
        assertThat(output).contains("[" + requestId + " u=]")
                .contains("POST /api/v1/some/future/endpoint 401 ");
    }

    @Test
    @DisplayName("클라이언트가 보낸 안전한 요청 ID는 그대로 이어받고, 하류에도 같은 값이 간다")
    void safeIncomingId_isPropagated(CapturedOutput output) throws Exception {
        MockHttpServletResponse response = mockMvc.perform(get("/api/v1/home")
                        .header(REQUEST_ID_HEADER, "front-req.123_A"))
                .andExpect(status().isOk())
                .andReturn().getResponse();

        assertThat(response.getHeaders(REQUEST_ID_HEADER)).containsExactly("front-req.123_A");
        assertThat(receivedRequestId.get("/api/v1/home")).isEqualTo("front-req.123_A");
        assertThat(output).contains("[front-req.123_A u=]");
    }

    /**
     * V1 은 개행이 든 값으로 시험했지만, 게이트웨이에서는 Security 의 방화벽(StrictHttpFirewall)이 개행 헤더를
     * 먼저 거부한다 — 개행 케이스는 필터 단위 테스트(configuration:web)가 본다. 여기서는 방화벽은 통과하지만
     * 형식 검사에 걸리는 값으로 <b>correlation 칸을 위조</b>(다른 사용자인 척)하려는 시도를 본다.
     */
    @Test
    @DisplayName("★ 형식이 틀린 요청 ID는 버리고 새로 고른다 — 로그의 요청 ID·userId 칸을 위조하지 못한다")
    void maliciousIncomingId_isReplaced(CapturedOutput output) throws Exception {
        String forged = "evil u=999] FAKE";

        String requestId = mockMvc.perform(get("/api/v1/legal/TERMS").header(REQUEST_ID_HEADER, forged))
                .andReturn().getResponse().getHeader(REQUEST_ID_HEADER);

        assertThat(requestId).matches("[0-9a-f]{32}");
        assertThat(output).doesNotContain("[evil u=999]").contains("[" + requestId + " u=]");
    }

    @Test
    @DisplayName("★ 인증된 요청엔 userId가 붙고, 요청이 끝나면 MDC가 비워진다(스레드 재사용 시 섞이지 않는다)")
    void authenticatedRequest_carriesUserId_andMdcIsCleared(CapturedOutput output) throws Exception {
        mockMvc.perform(get("/api/v1/notifications")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestTokens.valid(secret)))
                .andExpect(status().isOk());

        assertThat(output).containsPattern(
                "\\[[0-9a-f]{32} u=" + TestTokens.USER_ID + "].*GET /api/v1/notifications 200 ");
        // MockMvc는 요청을 이 테스트 스레드에서 돌린다 → 여기 남아 있으면 운영에선 다음 요청에 섞인다.
        assertThat(MDC.get(RequestLogKeys.REQUEST_ID)).isNull();
        assertThat(MDC.get(RequestLogKeys.USER_ID)).isNull();
    }

    @Test
    @DisplayName("쿼리스트링은 로그에 남지 않는다")
    void queryString_isNotLogged(CapturedOutput output) throws Exception {
        mockMvc.perform(get("/api/v1/products").queryParam("secret", "do-not-log-me"));

        assertThat(output).contains("GET /api/v1/products ").doesNotContain("do-not-log-me");
    }

    @Test
    @DisplayName("★ 요청 ID 는 하류로 전파된 traceparent 의 trace-id 와 같고, 응답의 X-Request-Id 는 하나뿐이다")
    void requestId_matchesPropagatedTraceId_andIsNotDuplicated() throws Exception {
        MockHttpServletResponse response = mockMvc.perform(get("/api/v1/survey/questions"))
                .andExpect(status().isOk())
                .andReturn().getResponse();

        String traceparent = receivedTraceparent.get("/api/v1/survey/questions");
        assertThat(traceparent).isNotNull();
        // 하류도 같은 값을 붙여 돌려보내지만, 클라이언트가 받는 헤더는 게이트웨이가 정한 한 개여야 한다.
        assertThat(response.getHeaders(REQUEST_ID_HEADER)).containsExactly(traceparent.substring(3, 35));
    }
}
