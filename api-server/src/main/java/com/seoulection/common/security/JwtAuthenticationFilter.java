package com.seoulection.common.security;

import com.seoulection.common.UnauthenticatedException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * {@code Authorization: Bearer <token>} 헤더를 읽어 {@code SecurityContext}에 인증 주체를 채운다.
 *
 * <p><b>이 필터는 요청을 거부하지 않는다.</b> 헤더가 없거나·형식이 틀리거나·검증에 실패하면
 * {@code SecurityContext}를 <b>비워둔 채 통과</b>시킨다. 거부는 {@code SecurityConfig}의
 * {@code authorizeHttpRequests}가 판단하고, 401 응답은 {@link ApiResponseAuthenticationEntryPoint}가 쓴다.
 *
 * <p>이렇게 나눈 이유: 공개 엔드포인트(로그인·회원가입)는 토큰이 없는 게 정상이다.
 * 필터가 직접 거부하면 공개 엔드포인트까지 막히므로, "누구인지 알아내는 일"과
 * "들여보낼지 정하는 일"을 분리한다.
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final TokenVerifier tokenVerifier;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String token = extractBearerToken(request);
        if (token != null) {
            try {
                AuthenticatedUser user = tokenVerifier.verify(token);
                var authentication = new UsernamePasswordAuthenticationToken(user, null, List.of());
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (UnauthenticatedException e) {
                // 위조·만료·취소 — 인증 없이 통과시킨다. 보호 엔드포인트면 EntryPoint가 401을 낸다.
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
