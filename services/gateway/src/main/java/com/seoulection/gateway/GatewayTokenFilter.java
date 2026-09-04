package com.seoulection.gateway;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * 토큰의 <b>서명과 만료만</b> 확인한다. 취소(로그아웃·세대 무효화)는 확인하지 않는다.
 *
 * <p><b>왜 취소를 안 보나</b>(research.md R3): 취소 상태는 Redis 에 있고, 그걸 보려면 게이트웨이가
 * 토큰 저장소에 붙어야 한다. 그러면 게이트웨이가 상태를 갖게 되고 identity 와 저장소를 공유하게 된다.
 * 지금 단계에서는 <b>하류 서비스가 여전히 전체 검증(취소 포함)을 한다</b> — 게이트웨이는 명백히
 * 잘못된 토큰을 일찍 걸러내는 <b>최적화</b>일 뿐이다(contracts/gateway-routes.md 불변조건 2).
 *
 * <p>🔴 <b>그래서 이 필터만 믿고 하류의 검증을 걷어내면 로그아웃이 무효가 된다.</b>
 * 게이트웨이가 취소까지 보게 만드는 것은 별도 태스크(T038o)이며, 그때까지 하류는 그대로 둔다.
 *
 * <p>⚠️ 거부는 여기서 하지 않는다 — 주체를 만들지 않고 넘길 뿐이고, 실제 거부는
 * {@code authorizeHttpRequests} 가 한다. 필터가 직접 거부하면 <b>공개 경로까지 막힌다.</b>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GatewayTokenFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtDecoder jwtDecoder;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String token = extractBearerToken(request);
        if (token != null) {
            try {
                var jwt = jwtDecoder.decode(token); // 서명 + 만료(exp) 검증
                var authentication = new UsernamePasswordAuthenticationToken(
                        jwt.getSubject(), null, List.of());
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (JwtException e) {
                // 사유를 로그에만 남기고 응답에는 싣지 않는다(SC-003).
                log.debug("게이트웨이 토큰 검증 실패 — 주체를 만들지 않는다", e);
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }

    /** 헤더가 없거나 {@code Bearer } 접두사가 아니거나 값이 비면 {@code null}(= 인증 정보 없음). */
    private String extractBearerToken(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            return null;
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();
        return token.isEmpty() ? null : token;
    }
}
