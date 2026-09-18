package com.seoulection.gateway.adapter.in.filter;

import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.configuration.security.AuthenticationHeaders;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 하류로 나가는 요청의 <b>신원 헤더를 게이트웨이가 다시 쓴다</b>(T038n, FR-010a, research.md R3 ①).
 *
 * <ol>
 *   <li>클라이언트가 보낸 {@code X-Seoulection-*} 헤더를 <b>전부 지운다</b> — 인증 여부와 무관하게, 모든 요청에서.</li>
 *   <li>토큰 검증을 통과한 요청이면 {@link AuthenticatedUser} 에서 신원 헤더 셋을 붙인다.</li>
 * </ol>
 *
 * <p>🔴 <b>덮어쓰기가 아니라 제거 후 주입이다.</b> 덮어쓰기에 기대면 대소문자를 바꾼 이름·같은 헤더 두 번 보내기처럼
 * 원래 값이 살아남는 경로가 생긴다. 여기서는 요청을 감싸 하류가 <b>원본의 신원 헤더를 아예 볼 수 없게</b> 한다.
 * header 모드 서비스는 이 헤더를 검증 없이 믿으므로, 하나라도 새면 401 이 아니라 <b>완전한 신분 위조</b>다.
 *
 * <p>⚠️ <b>위치는 {@code AuthorizationFilter} 뒤</b>다({@link GatewaySecurityConfig}). 여기 닿았다는 것은 이미
 * 들여보내기로 결정됐다는 뜻이다. 거부된 요청은 하류로 나가지 않는다.
 *
 * <p>⚠️ <b>빈({@code @Component})으로 만들지 말 것.</b> Boot 는 {@code Filter} 빈을 서블릿 필터로도 자동 등록한다 —
 * 보안 체인 밖에서 한 번 더 걸리는 경로가 생긴다. 설정 클래스가 {@code new} 로 만들어 체인 안에만 둔다.
 * 다른 패키지(config)에서 만들기 때문에 클래스는 public 이다 — public 이어도 빈이 아니면 자동 등록되지 않는다.
 *
 * <p>⚠️ {@code Authorization} 헤더는 <b>그대로 넘긴다.</b> identity 는 token 모드라 그 토큰을 직접 검증한다 —
 * 지우면 로그인 뒤의 identity API(내 정보·동의·로그아웃 등)가 전부 401 이 된다.
 * (skin 은 2026-09-17 부터 사용자 토큰을 전달하지 않고 서비스 키로 identity 내부 API 를 부른다.)
 */
public class GatewayIdentityHeaderFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        filterChain.doFilter(new IdentityHeaderRequest(request, identityHeadersOf(currentUser())), response);
    }

    /**
     * 검증된 주체. {@code JwtAuthenticationFilter} 만이 {@link AuthenticatedUser} 를 주체로 넣는다 —
     * 익명 요청의 주체는 {@code "anonymousUser"} 문자열이라 여기서 걸러진다.
     */
    private AuthenticatedUser currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser user) {
            return user;
        }
        return null;
    }

    /** 하류에 붙일 신원 헤더. 주체가 없으면 <b>빈 맵</b> — 제거만 하고 아무것도 붙이지 않는다. */
    private Map<String, String> identityHeadersOf(AuthenticatedUser user) {
        // 이름 비교를 대소문자 무관으로 — HTTP 헤더 이름은 대소문자를 구분하지 않는다.
        Map<String, String> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        if (user != null) {
            headers.put(AuthenticationHeaders.USER_ID, String.valueOf(user.userId()));
            headers.put(AuthenticationHeaders.TOKEN_ID, user.tokenId());
            // HeaderAuthenticationFilter 가 epoch seconds 로 읽는다.
            headers.put(AuthenticationHeaders.TOKEN_EXPIRES_AT, String.valueOf(user.expiresAt().getEpochSecond()));
        }
        return Collections.unmodifiableMap(headers);
    }

    /** 신원 헤더(접두사 기준, 대소문자 무시)인가. public 인 이유: 통합 테스트(루트 패키지)가 "하류에 새지 않았나"를 같은 판정으로 본다. */
    public static boolean isIdentityHeader(String name) {
        String prefix = AuthenticationHeaders.PREFIX;
        return name != null && name.regionMatches(true, 0, prefix, 0, prefix.length());
    }

    /**
     * 신원 헤더에 대해서는 <b>원본 요청을 전혀 보지 않고</b> 게이트웨이가 정한 값만 보여준다.
     * 프록시는 {@code getHeaderNames()}·{@code getHeaders()} 로 하류 요청의 헤더를 만든다.
     */
    private static final class IdentityHeaderRequest extends HttpServletRequestWrapper {

        private final Map<String, String> identityHeaders;

        IdentityHeaderRequest(HttpServletRequest request, Map<String, String> identityHeaders) {
            super(request);
            this.identityHeaders = identityHeaders;
        }

        @Override
        public String getHeader(String name) {
            return isIdentityHeader(name) ? identityHeaders.get(name) : super.getHeader(name);
        }

        @Override
        public Enumeration<String> getHeaders(String name) {
            if (!isIdentityHeader(name)) {
                return super.getHeaders(name);
            }
            String value = identityHeaders.get(name);
            return Collections.enumeration(value == null ? List.of() : List.of(value));
        }

        // ⚠️ 래퍼의 기본 getIntHeader·getDateHeader 는 위 getHeader 를 거치지 않고 <b>원본에 직접 위임</b>한다 —
        //    막지 않으면 이 둘로 클라이언트가 보낸 신원 헤더를 읽을 수 있다.
        @Override
        public int getIntHeader(String name) {
            if (!isIdentityHeader(name)) {
                return super.getIntHeader(name);
            }
            String value = getHeader(name);
            return value == null ? -1 : Integer.parseInt(value);
        }

        @Override
        public long getDateHeader(String name) {
            if (!isIdentityHeader(name)) {
                return super.getDateHeader(name);
            }
            if (getHeader(name) == null) {
                return -1; // 서블릿 규약: 헤더가 없으면 -1
            }
            // 신원 헤더는 날짜 형식이 아니다(만료 시각도 epoch seconds 정수다).
            throw new IllegalArgumentException("신원 헤더는 날짜 헤더가 아니다: " + name);
        }

        @Override
        public Enumeration<String> getHeaderNames() {
            var names = new LinkedHashSet<String>();
            super.getHeaderNames().asIterator().forEachRemaining(name -> {
                if (!isIdentityHeader(name)) {
                    names.add(name);
                }
            });
            names.addAll(identityHeaders.keySet());
            return Collections.enumeration(names);
        }
    }
}
