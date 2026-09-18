package com.seoulection.configuration.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * 서비스 간 내부 API({@code /internal/**})의 관문 — {@code X-Service-Key} 가 맞아야 컨트롤러에 닿는다.
 *
 * <p><b>왜 컨트롤러가 아니라 필터인가:</b> 키 검사를 컨트롤러마다 복사하면, 새 내부 API 를 만든 사람이 그 한 줄을
 * 빠뜨리는 순간 <b>그 문은 조용히 열린다</b>(2026-09-14 확인: identity {@code /internal/**} 가 그렇게 열려 있었다 —
 * 알림 수신에 동의한 사용자 목록이 누구에게나 나갔다). 경로로 거는 필터는 빠뜨릴 수가 없다.
 *
 * <p>⚠️ <b>{@code @Component} 로 만들지 않는다.</b> 이 패키지를 스캔하는 모든 서비스(게이트웨이 포함)에 조용히 걸리고,
 * 아직 키를 보내지 않는 호출자(예: notification → product 피드)가 한꺼번에 403 이 된다. 쓰는 서비스가 자기
 * {@code SecurityConfig} 에서 {@code new} 로 만들어 체인에 끼운다 — 적용 범위가 설정 코드에 드러난다.
 *
 * <p>🔴 <b>서버 쪽 키가 비어 있으면 무엇이 오든 거부한다</b>(fail-closed). 이 검사가 없으면 "서버 키 빈 값 + 요청 키 빈 값"이
 * {@link MessageDigest#isEqual} 로 <b>일치</b>가 되어 통과한다.
 *
 * <p>증명하는 것은 "우리 서비스가 불렀다"뿐이다 — 어느 사용자인지는 담지 않는다. 키 하나를 전 서비스가 공유하므로
 * 한 곳에서 새면 모든 내부 API 가 열린다(서비스별 키는 아직 두지 않았다).
 */
public class ServiceKeyFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Service-Key";
    static final String INTERNAL_PATH = "/internal";

    private static final Logger log = LoggerFactory.getLogger(ServiceKeyFilter.class);

    private final byte[] expectedKey;
    private final ApiResponseErrorWriter errorWriter;

    public ServiceKeyFilter(String serviceKey, ApiResponseErrorWriter errorWriter) {
        this.expectedKey = serviceKey == null ? new byte[0] : serviceKey.getBytes(StandardCharsets.UTF_8);
        this.errorWriter = errorWriter;
        if (expectedKey.length == 0) {
            log.warn("서비스 키(app.service-api-key)가 비어 있다 — 모든 내부 API(/internal/**) 호출이 403 으로 거부된다.");
        }
    }

    /** {@code /internal} 로 시작하는 경로만 검사한다. 나머지(사용자 API)는 손대지 않고 통과시킨다. */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return !(path.equals(INTERNAL_PATH) || path.startsWith(INTERNAL_PATH + "/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (!matches(request.getHeader(HEADER))) {
            // 키 값·길이는 남기지 않는다 — 로그가 새면 키를 추측하는 단서가 된다.
            log.warn("서비스 키 불일치 — 내부 API 거부: {} {}", request.getMethod(), request.getRequestURI());
            // 본문은 컨트롤러가 키를 검사하던 때(product·skin)와 같다 — 호출자가 두 경로를 구분할 필요가 없다.
            errorWriter.write(response, HttpStatus.FORBIDDEN, "ACCESS_DENIED", "The requested resource is unavailable.");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private boolean matches(String providedKey) {
        if (expectedKey.length == 0 || providedKey == null) {
            return false;
        }
        // 상수 시간 비교 — String.equals 는 첫 불일치에서 멈춰 응답 시간으로 키를 한 글자씩 알아낼 수 있다.
        return MessageDigest.isEqual(expectedKey, providedKey.getBytes(StandardCharsets.UTF_8));
    }
}
