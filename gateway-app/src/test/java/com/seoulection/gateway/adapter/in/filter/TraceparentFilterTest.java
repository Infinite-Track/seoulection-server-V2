package com.seoulection.gateway.adapter.in.filter;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.TraceFlags;
import io.opentelemetry.api.trace.TraceState;
import io.opentelemetry.context.Scope;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * agent 가 있을 때와 없을 때 이 필터가 하는 일. 하류까지의 전파는 {@code GatewayProxyTest} 가 본다(agent 없는 경로).
 */
class TraceparentFilterTest {

    final TraceparentFilter filter = new TraceparentFilter();

    @Test
    @DisplayName("agent 가 없으면 traceparent 를 새로 만들어 요청에 싣는다")
    void withoutAgent_generatesTraceparent() throws Exception {
        AtomicReference<HttpServletRequest> seen = new AtomicReference<>();

        filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(),
                (req, res) -> seen.set((HttpServletRequest) req));

        assertThat(seen.get().getHeader(TraceparentFilter.HEADER))
                .matches("^00-[0-9a-f]{32}-[0-9a-f]{16}-01$");
    }

    @Test
    @DisplayName("★ agent 가 있으면 새로 만들지 않는다 — 요청을 감싸지 않고 MDC 에는 agent 의 trace id 를 둔다")
    void withAgent_usesAgentTraceIdAndDoesNotWrap() throws Exception {
        String agentTraceId = "0af7651916cd43dd8448eb211c80319c";
        MockHttpServletRequest request = new MockHttpServletRequest();
        AtomicReference<HttpServletRequest> seen = new AtomicReference<>();
        AtomicReference<String> mdcTraceId = new AtomicReference<>();

        SpanContext context = SpanContext.create(agentTraceId, "b7ad6b7169203331", TraceFlags.getDefault(), TraceState.getDefault());
        try (Scope ignored = Span.wrap(context).makeCurrent()) {
            filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {
                seen.set((HttpServletRequest) req);
                mdcTraceId.set(MDC.get("traceId"));
            });
        }

        // 감쌌다면 traceparent 가 생겨 있다 — 하류로 나갈 값은 agent 가 직접 넣는다.
        assertThat(seen.get()).isSameAs(request);
        assertThat(seen.get().getHeader(TraceparentFilter.HEADER)).isNull();
        assertThat(mdcTraceId.get()).isEqualTo(agentTraceId);
        assertThat(MDC.get("traceId")).isNull();
    }
}
