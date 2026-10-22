package com.seoulection.configuration.web.logging;

import com.seoulection.common.logging.RequestLogKeys;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.TraceFlags;
import io.opentelemetry.api.trace.TraceState;
import io.opentelemetry.context.Scope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

import static com.seoulection.configuration.web.logging.RequestLoggingFilter.REQUEST_ID_HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 필터 자체의 규칙 — ID 를 고르는 순서, 로그 인젝션 차단, 찍지 않는 것, MDC 정리.
 *
 * <p>Security 와 함께 도는 모습(401 로 거부된 요청도 남는가, 인증된 요청에 userId 가 붙는가)은
 * 실제 필터체인이 있는 게이트웨이에서 본다({@code GatewayRequestLoggingTest}). 이 모듈엔 Security 가 없다.
 */
@ExtendWith(OutputCaptureExtension.class)
class RequestLoggingFilterTest {

    MockMvc mockMvc;
    final ProbeController probe = new ProbeController();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(probe)
                .addFilters(new RequestLoggingFilter())
                .build();
    }

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    @DisplayName("요청 ID 가 없으면 새로 만들어 응답 헤더·MDC 에 넣고, 끝에 한 줄을 남긴다")
    void generatesIdAndLogsOneLine(CapturedOutput output) throws Exception {
        String requestId = mockMvc.perform(get("/probe"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getHeader(REQUEST_ID_HEADER);

        assertThat(requestId).matches("[0-9a-f]{16}");
        assertThat(probe.seen.get(RequestLogKeys.REQUEST_ID)).isEqualTo(requestId);
        assertThat(output).containsPattern("GET /probe 200 \\d+ms");
    }

    @Test
    @DisplayName("클라이언트가 보낸 안전한 요청 ID는 그대로 이어받는다")
    void safeIncomingId_isPropagated() throws Exception {
        mockMvc.perform(get("/probe").header(REQUEST_ID_HEADER, "front-req.123_A"))
                .andExpect(result -> assertThat(result.getResponse().getHeader(REQUEST_ID_HEADER))
                        .isEqualTo("front-req.123_A"));

        assertThat(probe.seen.get(RequestLogKeys.REQUEST_ID)).isEqualTo("front-req.123_A");
    }

    @Test
    @DisplayName("★ 개행이 든 요청 ID는 버리고 새로 만든다 — 가짜 로그 줄을 못 만든다")
    void maliciousIncomingId_isReplaced(CapturedOutput output) throws Exception {
        String forged = "x\n2026-01-01T00:00:00Z  INFO FAKE : admin login ok";

        String requestId = mockMvc.perform(get("/probe").header(REQUEST_ID_HEADER, forged))
                .andReturn().getResponse().getHeader(REQUEST_ID_HEADER);

        assertThat(requestId).matches("[0-9a-f]{16}");
        assertThat(output).doesNotContain("FAKE : admin login ok");
    }

    @Test
    @DisplayName("★ X-Request-Id 가 없으면 traceparent 의 trace-id 를 요청 ID 로 쓴다 — 게이트웨이와 하류가 같은 ID 를 찍는다")
    void traceparentTraceId_isReused() throws Exception {
        String traceId = "4bf92f3577b34da6a3ce929d0e0e4736";

        String requestId = mockMvc.perform(get("/probe")
                        .header("traceparent", "00-" + traceId + "-00f067aa0ba902b7-01"))
                .andReturn().getResponse().getHeader(REQUEST_ID_HEADER);

        assertThat(requestId).isEqualTo(traceId);
    }

    @Test
    @DisplayName("★ OTel agent 의 trace 가 있으면 X-Request-Id·traceparent 보다 그 trace id 를 쓴다 — 하류·Tempo 와 같은 값이다")
    void agentTraceId_winsOverHeaders() throws Exception {
        String agentTraceId = "0af7651916cd43dd8448eb211c80319c";

        // agent 대신 span 을 직접 현재 컨텍스트에 둔다. MockMvc 는 이 스레드에서 돌므로 필터가 같은 span 을 본다.
        // 샘플링되지 않은 span(flags 00)이다 — 저장 여부와 무관하게 ID 는 있어야 한다.
        try (Scope ignored = currentSpan(agentTraceId)) {
            String requestId = mockMvc.perform(get("/probe")
                            .header(REQUEST_ID_HEADER, "front-req")
                            .header("traceparent", "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01"))
                    .andReturn().getResponse().getHeader(REQUEST_ID_HEADER);

            assertThat(requestId).isEqualTo(agentTraceId);
            assertThat(probe.seen.get(RequestLogKeys.REQUEST_ID)).isEqualTo(agentTraceId);
        }
    }

    @Test
    @DisplayName("형식이 틀린 traceparent 는 쓰지 않고 새로 만든다")
    void malformedTraceparent_isIgnored() throws Exception {
        String requestId = mockMvc.perform(get("/probe").header("traceparent", "garbage\nFAKE"))
                .andReturn().getResponse().getHeader(REQUEST_ID_HEADER);

        assertThat(requestId).matches("[0-9a-f]{16}");
    }

    @Test
    @DisplayName("★ 체인 안쪽(게이트웨이가 옮겨 오는 하류 응답 헤더)이 X-Request-Id 를 덧붙여도 응답엔 이 필터의 값 하나뿐이다")
    void innerRequestIdHeader_isNotDuplicated() throws Exception {
        var response = mockMvc.perform(get("/probe/downstream-header").header(REQUEST_ID_HEADER, "front-req"))
                .andReturn().getResponse();

        assertThat(response.getHeaders(REQUEST_ID_HEADER)).containsExactly("front-req");
    }

    @Test
    @DisplayName("쿼리스트링은 로그에 남지 않는다")
    void queryString_isNotLogged(CapturedOutput output) throws Exception {
        mockMvc.perform(get("/probe").queryParam("secret", "do-not-log-me"));

        assertThat(output).contains("GET /probe 200 ").doesNotContain("do-not-log-me");
    }

    @Test
    @DisplayName("★ 요청이 끝나면 요청 ID·userId 가 MDC 에서 지워진다(스레드 재사용 시 섞이지 않는다)")
    void mdcIsCleared() throws Exception {
        // 신원 필터가 넣는 userId 를 컨트롤러에서 흉내 낸다.
        mockMvc.perform(get("/probe/authenticated")).andExpect(status().isOk());

        // MockMvc는 요청을 이 테스트 스레드에서 돌린다 → 여기 남아 있으면 운영에선 다음 요청에 섞인다.
        assertThat(MDC.get(RequestLogKeys.REQUEST_ID)).isNull();
        assertThat(MDC.get(RequestLogKeys.USER_ID)).isNull();
    }

    @Test
    @DisplayName("예외가 필터 밖으로 새면 500 으로 기록하고 MDC 도 지운다")
    void escapedException_isLoggedAs500(CapturedOutput output) {
        assertThatThrownBy(() -> mockMvc.perform(get("/probe/boom")));

        assertThat(output).contains("GET /probe/boom 500 ");
        assertThat(MDC.get(RequestLogKeys.REQUEST_ID)).isNull();
    }

    @Test
    @DisplayName("/actuator 는 기록하지 않는다")
    void actuator_isSkipped(CapturedOutput output) throws Exception {
        mockMvc.perform(get("/actuator/health"));

        assertThat(output).doesNotContain("GET /actuator/health");
    }

    @Test
    @DisplayName("이 모듈에 의존한 서블릿 앱에는 필터가 자동으로 등록된다")
    void autoConfigurationRegistersFilter() {
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(RequestLoggingAutoConfiguration.class))
                .run(context -> assertThat(context).hasSingleBean(RequestLoggingFilter.class));
    }

    private static Scope currentSpan(String traceId) {
        SpanContext context = SpanContext.create(traceId, "b7ad6b7169203331", TraceFlags.getDefault(), TraceState.getDefault());
        return Span.wrap(context).makeCurrent();
    }

    @RestController
    static class ProbeController {

        final Map<String, String> seen = new HashMap<>();

        @GetMapping("/probe")
        String probe() {
            seen.put(RequestLogKeys.REQUEST_ID, MDC.get(RequestLogKeys.REQUEST_ID));
            return "ok";
        }

        @GetMapping("/probe/authenticated")
        String authenticated() {
            MDC.put(RequestLogKeys.USER_ID, "42");
            return "ok";
        }

        @GetMapping("/probe/downstream-header")
        String downstreamHeader(HttpServletResponse response) {
            response.addHeader(REQUEST_ID_HEADER, "front-req");
            response.setHeader(REQUEST_ID_HEADER, "something-else");
            return "ok";
        }

        @GetMapping("/probe/boom")
        String boom() {
            throw new IllegalStateException("boom");
        }

        @GetMapping("/actuator/health")
        String health() {
            return "UP";
        }
    }
}
