package com.seoulection.configuration.web.logging;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;

/**
 * OTel Java agent 가 지금 요청에 붙인 trace id 를 읽는다.
 *
 * <p><b>왜 agent 의 값인가:</b> 운영(observability.enabled)에서는 agent 가 요청이 들어오는 순간 서블릿 필터보다 먼저
 * trace 를 시작하고, 하류로 나가는 요청의 {@code traceparent} 를 <b>자기 값으로 덮어쓴다</b>. 하류 로그와 Tempo 에 남는 것도
 * 이 값이다. 게이트웨이가 따로 만든 값을 쓰면 게이트웨이 로그만 다른 ID 를 찍는다(2026-10-22 운영에서 확인 — 30건 중 Tempo 조회 0건).
 *
 * <p>agent 는 앱 클래스패스의 {@code opentelemetry-api} 를 자기 구현으로 이어 준다. agent 가 없으면(로컬·테스트,
 * {@code OTEL_SDK_DISABLED=true}) {@link Span#current()} 가 무효 span 이라 {@code null} 을 돌려준다 → 호출자가 예전 방식으로 고른다.
 *
 * <p>⚠️ agent 가 MDC 에 넣는 {@code trace_id} 는 <b>로그 이벤트에만</b> 붙는다 — {@code MDC.get("trace_id")} 로는 비어 있다.
 * 그래서 MDC 가 아니라 API 로 읽는다.
 */
public final class AgentTrace {

    private AgentTrace() {
    }

    /** 유효한 trace 가 있으면 trace id(32 hex), 없으면 {@code null}. 샘플링(10%) 여부와 무관하게 요청마다 있다. */
    public static String currentTraceId() {
        SpanContext context = Span.current().getSpanContext();
        return context.isValid() ? context.getTraceId() : null;
    }
}
