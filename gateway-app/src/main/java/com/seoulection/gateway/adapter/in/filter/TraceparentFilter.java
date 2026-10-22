package com.seoulection.gateway.adapter.in.filter;

import com.seoulection.configuration.web.logging.AgentTrace;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HexFormat;

/**
 * 요청마다 추적 식별자를 보장한다 — W3C Trace Context 의 {@code traceparent}(R10, FR-020).
 *
 * <p>게이트웨이가 유일한 진입점이므로 <b>여기가 식별자가 태어나는 유일한 자리</b>다.
 * 하류 서비스는 받은 값을 그대로 쓰고, 로그에 남기면 한 요청이 서비스를 넘나든 경로가 이어진다.
 *
 * <p>⚠️ 클라이언트가 이미 보낸 {@code traceparent} 는 <b>그대로 존중한다</b> — 프론트나 모니터링
 * 도구가 시작한 추적을 게이트웨이가 끊으면 그 앞 구간이 사라진다. 다만 형식이 틀리면 새로 만든다.
 *
 * <p>🔴 <b>OTel agent 가 켜져 있으면 아무것도 만들지 않는다.</b> agent 가 이 필터보다 먼저 trace 를 시작하고 하류로 나가는
 * {@code traceparent} 를 자기 값으로 덮어쓰므로, 여기서 만든 값은 게이트웨이 로그에만 남고 하류·Tempo 와 갈라진다
 * (2026-10-22 운영에서 확인). 이 필터의 생성은 agent 가 없을 때(로컬·테스트)의 대체 수단이다.
 *
 * <p>🔴 이 필터를 신원 헤더 처리(T038n)와 <b>혼동하지 말 것</b>. 추적 식별자는 위조돼도
 * 로그가 지저분해질 뿐이지만, 신원 헤더는 위조되면 그대로 인증 우회다. 둘의 신뢰 등급이 다르다.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceparentFilter extends OncePerRequestFilter {

    static final String HEADER = "traceparent";
    private static final String MDC_KEY = "traceId";

    /** version(00) - trace-id(32 hex) - parent-id(16 hex) - flags(01=sampled) */
    private static final int TRACE_ID_BYTES = 16;
    private static final int SPAN_ID_BYTES = 8;

    private final SecureRandom random = new SecureRandom();

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String agentTraceId = AgentTrace.currentTraceId();
        if (agentTraceId != null) {
            // 전파는 agent 가 한다 — 요청을 감싸지 않는다.
            MDC.put(MDC_KEY, agentTraceId);
            try {
                filterChain.doFilter(request, response);
            } finally {
                MDC.remove(MDC_KEY);
            }
            return;
        }
        String incoming = request.getHeader(HEADER);
        String traceparent = isWellFormed(incoming) ? incoming : generate();

        MDC.put(MDC_KEY, traceId(traceparent));
        try {
            // 하류로 나갈 요청에 실리도록 요청 자체를 감싼다.
            // ⚠️ 응답 헤더에 붙이는 것으로는 부족하다 — 전파는 **요청 방향**이다.
            filterChain.doFilter(wrap(request, traceparent), response);
        } finally {
            MDC.remove(MDC_KEY);
        }
    }

    /** {@code 00-<32hex>-<16hex>-<2hex>} 인지만 본다. 느슨하게 보되 틀린 값은 쓰지 않는다. */
    private boolean isWellFormed(String value) {
        return value != null && value.matches("^[0-9a-f]{2}-[0-9a-f]{32}-[0-9a-f]{16}-[0-9a-f]{2}$");
    }

    private String generate() {
        byte[] trace = new byte[TRACE_ID_BYTES];
        byte[] span = new byte[SPAN_ID_BYTES];
        random.nextBytes(trace);
        random.nextBytes(span);
        HexFormat hex = HexFormat.of();
        return "00-" + hex.formatHex(trace) + "-" + hex.formatHex(span) + "-01";
    }

    private String traceId(String traceparent) {
        return traceparent.substring(3, 35);
    }

    private HttpServletRequestWrapper wrap(HttpServletRequest request, String traceparent) {
        return new HttpServletRequestWrapper(request) {
            @Override
            public String getHeader(String name) {
                return HEADER.equalsIgnoreCase(name) ? traceparent : super.getHeader(name);
            }

            @Override
            public Enumeration<String> getHeaders(String name) {
                return HEADER.equalsIgnoreCase(name)
                        ? Collections.enumeration(java.util.List.of(traceparent))
                        : super.getHeaders(name);
            }

            @Override
            public Enumeration<String> getHeaderNames() {
                var names = new java.util.LinkedHashSet<String>();
                super.getHeaderNames().asIterator().forEachRemaining(names::add);
                names.add(HEADER);
                return Collections.enumeration(names);
            }
        };
    }
}
