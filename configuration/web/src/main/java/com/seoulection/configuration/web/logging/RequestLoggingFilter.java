package com.seoulection.configuration.web.logging;

import com.seoulection.common.logging.RequestLogKeys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 요청마다 <b>요청 ID</b>를 붙이고, 끝날 때 <b>한 줄</b>을 남긴다:
 * {@code POST /api/v1/skin/analyze 422 3120ms}. 요청 ID·userId는 로그 패턴(MDC)으로 같은 줄에 붙는다.
 * (V1 #75 의 같은 이름 필터를 옮긴 것. 등록은 {@link RequestLoggingAutoConfiguration} 이 한다.)
 *
 * <p><b>요청 ID를 정하는 순서</b> — 게이트웨이와 하류 서비스가 <b>같은 ID</b>를 찍게 하는 것이 목적이다:
 * <ol>
 *   <li>OTel agent 가 붙인 trace id 가 있으면 그것을 쓴다({@link AgentTrace}). 하류 로그·Tempo 트레이스와 같은 값이다.
 *       🔴 클라이언트의 {@code X-Request-Id} 보다 앞선다 — 뒤로 두면 그 헤더를 보낸 요청만 다시 Tempo 와 갈라진다.
 *       아래 셋은 agent 가 없을 때(로컬·테스트)의 순서다.</li>
 *   <li>클라이언트가 보낸 {@code X-Request-Id} 가 안전한 형식이면 그대로 이어받는다(V1 동작).
 *       게이트웨이는 이 헤더를 하류로 그대로 넘기므로 하류도 같은 값을 고른다.</li>
 *   <li>없으면 {@code traceparent} 의 trace-id(32 hex)를 쓴다. 게이트웨이의 {@code TraceparentFilter}
 *       가 이 필터보다 먼저 돌며 이 값을 만들거나 이어받고 <b>하류로 전파</b>한다 — 그래서 새 전파 수단을
 *       만들지 않고 그 값을 재사용한다.</li>
 *   <li>둘 다 없으면(게이트웨이를 거치지 않은 직접 호출) 새로 만든다(16 hex).</li>
 * </ol>
 *
 * <p><b>응답 헤더는 이 필터가 정한 한 개뿐이다.</b> 게이트웨이 뒤의 하류 서비스도 이 필터를 가지므로 자기 응답에
 * 같은 헤더를 붙이고, 게이트웨이 프록시는 하류 응답 헤더를 {@code addHeader} 로 옮긴다 — 그대로 두면 클라이언트가
 * {@code X-Request-Id: a, a} 처럼 두 개를 받는다(테스트로 확인). 그래서 체인 안쪽이 이 헤더를 다시 쓰는 것을 막는다.
 *
 * <p><b>왜 Security보다 앞인가:</b> Security 필터체인(order -100)이 401/403으로 되돌린 요청은
 * 그 뒤의 어떤 필터에도 도달하지 않는다. 이 필터가 바깥에서 감싸야 거부된 요청도 기록되고 ID를 받는다.
 *
 * <p><b>찍지 않는 것:</b> 쿼리스트링·헤더·본문. 토큰·비밀번호·셀카가 로그로 새는 경로가 된다.
 * ({@code getRequestURI()}는 쿼리스트링을 포함하지 않는다.)
 *
 * <p><b>userId를 MDC에서 읽는 이유:</b> 이 필터가 기록하는 시점엔 Security가 이미
 * {@code SecurityContext}를 비웠다. 신원 필터({@code JwtAuthenticationFilter}·{@code HeaderAuthenticationFilter})가
 * MDC에 넣어 둔 값은 이 필터의 {@code finally}까지 남는다.
 */
// 게이트웨이의 TraceparentFilter(HIGHEST_PRECEDENCE) 바로 뒤, Security(-100) 보다 앞.
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class RequestLoggingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);

    public static final String REQUEST_ID_HEADER = "X-Request-Id";
    static final String TRACEPARENT_HEADER = "traceparent";

    /**
     * 클라이언트가 보낸 ID는 이 형식일 때만 받는다. 그대로 믿으면 개행을 넣어
     * <b>가짜 로그 줄을 만들 수 있다</b>(로그 인젝션). 형식이 틀리면 버리고 새로 만든다.
     */
    private static final Pattern SAFE_REQUEST_ID = Pattern.compile("[A-Za-z0-9._-]{1,64}");
    /** {@code TraceparentFilter} 와 같은 판정 — version-traceid-parentid-flags. */
    private static final Pattern TRACEPARENT =
            Pattern.compile("[0-9a-f]{2}-([0-9a-f]{32})-[0-9a-f]{16}-[0-9a-f]{2}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String requestId = resolveRequestId(request);
        MDC.put(RequestLogKeys.REQUEST_ID, requestId);
        // 헤더는 본문이 쓰이기(커밋) 전에 넣어야 한다 — 체인 뒤에 넣으면 이미 나간 응답엔 안 붙는다.
        response.setHeader(REQUEST_ID_HEADER, requestId);

        long start = System.nanoTime();
        boolean escaped = true;
        try {
            filterChain.doFilter(request, new RequestIdOwningResponse(response));
            escaped = false;
        } finally {
            long elapsedMs = (System.nanoTime() - start) / 1_000_000;
            // 예외가 필터 밖으로 샜으면 응답 상태가 아직 200일 수 있다 → 컨테이너가 낼 500으로 기록한다.
            int status = escaped ? HttpServletResponse.SC_INTERNAL_SERVER_ERROR : response.getStatus();
            log.info("{} {} {} {}ms", request.getMethod(), request.getRequestURI(), status, elapsedMs);
            // 🔴 반드시 지운다. 톰캣 스레드는 재사용되므로 남겨 두면 다음 요청 로그에 이전 사용자가 찍힌다.
            MDC.remove(RequestLogKeys.REQUEST_ID);
            MDC.remove(RequestLogKeys.USER_ID);
        }
    }

    /** 관리 포트의 스크레이프(15초마다)는 기록하지 않는다 — 넣으면 로그 대부분이 그것으로 채워진다. */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getRequestURI().startsWith("/actuator");
    }

    /** 체인 안쪽(프록시가 옮겨 오는 하류 응답 헤더 포함)이 {@code X-Request-Id} 를 덧붙이거나 바꾸지 못하게 한다. */
    private static final class RequestIdOwningResponse extends HttpServletResponseWrapper {

        RequestIdOwningResponse(HttpServletResponse response) {
            super(response);
        }

        @Override
        public void setHeader(String name, String value) {
            if (!REQUEST_ID_HEADER.equalsIgnoreCase(name)) {
                super.setHeader(name, value);
            }
        }

        @Override
        public void addHeader(String name, String value) {
            if (!REQUEST_ID_HEADER.equalsIgnoreCase(name)) {
                super.addHeader(name, value);
            }
        }
    }

    private String resolveRequestId(HttpServletRequest request) {
        String agentTraceId = AgentTrace.currentTraceId();
        if (agentTraceId != null) {
            return agentTraceId;
        }
        String incoming = request.getHeader(REQUEST_ID_HEADER);
        if (incoming != null && SAFE_REQUEST_ID.matcher(incoming).matches()) {
            return incoming;
        }
        String traceparent = request.getHeader(TRACEPARENT_HEADER);
        if (traceparent != null) {
            var matcher = TRACEPARENT.matcher(traceparent);
            if (matcher.matches()) {
                return matcher.group(1);
            }
        }
        return UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }
}
