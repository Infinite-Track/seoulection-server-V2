package com.seoulection.configuration.security;

import com.seoulection.common.logging.RequestLogKeys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

/**
 * 게이트웨이가 붙인 <b>신원 헤더</b>를 읽어 요청 주체를 복원한다.
 * 토큰을 보지 않으므로 이 서비스는 서명 키도, 토큰 저장소도 필요 없다.
 *
 * <p>🔴 <b>이 필터는 헤더를 검증 없이 믿는다.</b> 그것이 이 설계의 전제이자 가장 큰 위험이다.
 * 따라서 다음 둘이 <b>반드시</b> 함께 성립해야 한다(research.md R3):
 * <ol>
 *   <li>게이트웨이가 클라이언트발 신원 헤더를 <b>먼저 제거</b>한다.</li>
 *   <li>게이트웨이를 <b>우회해 이 서비스에 닿는 경로가 없다</b>.</li>
 * </ol>
 * 둘 중 하나라도 깨지면 401 이 아니라 <b>완전한 신분 위조</b>가 된다.
 *
 * <p>⚠️ <b>기본값이 아니다.</b> {@code app.auth.mode=header} 를 명시한 서비스에서만 활성된다.
 * 기본값을 헤더 모드로 두면, 설정을 빠뜨린 서비스가 <b>게이트웨이 없이도 헤더를 믿게</b> 되어
 * 아무나 신원을 위조할 수 있다. 안전한 쪽(토큰 직접 검증)이 기본이어야 한다.
 */
@Component
@ConditionalOnProperty(name = "app.auth.mode", havingValue = "header")
public class HeaderAuthenticationFilter extends RequestIdentityFilter {

    private static final Logger log = LoggerFactory.getLogger(HeaderAuthenticationFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        AuthenticatedUser user = readIdentity(request);
        if (user != null) {
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(user, null, List.of()));
            // JwtAuthenticationFilter 와 같다 — header 모드 서비스의 로그 줄에도 userId가 붙는다.
            // 지우는 건 RequestLoggingFilter(configuration:web)의 finally가 한다.
            MDC.put(RequestLogKeys.USER_ID, String.valueOf(user.userId()));
        } else {
            // 신원을 못 읽었으면 비운 채 통과시킨다. 보호 엔드포인트면 EntryPoint 가 401 을 낸다.
            // ⚠️ 여기서 "익명이지만 통과"로 처리하면 안 된다 — SecurityContext 를 비우는 것이
            //    곧 "인증되지 않음"이고, 그 판정은 authorizeHttpRequests 가 한다.
            SecurityContextHolder.clearContext();
        }
        filterChain.doFilter(request, response);
    }

    /**
     * 세 헤더가 <b>모두</b> 있고 형식이 맞을 때만 주체를 만든다.
     *
     * <p>⚠️ 일부만 있는 요청을 받아들이면 안 된다. 사용자 식별자만 있고 토큰 식별자가 없으면
     * 그 사용자는 <b>로그아웃할 수 없는</b> 상태가 되는데, 요청 자체는 정상 처리되어 드러나지 않는다.
     */
    private AuthenticatedUser readIdentity(HttpServletRequest request) {
        String rawUserId = request.getHeader(AuthenticationHeaders.USER_ID);
        String tokenId = request.getHeader(AuthenticationHeaders.TOKEN_ID);
        String rawExpiresAt = request.getHeader(AuthenticationHeaders.TOKEN_EXPIRES_AT);

        if (isBlank(rawUserId) || isBlank(tokenId) || isBlank(rawExpiresAt)) {
            return null; // 헤더 없음 = 공개 요청이거나 게이트웨이가 통과시키지 않은 요청
        }
        try {
            return new AuthenticatedUser(
                    Long.valueOf(rawUserId.trim()),
                    tokenId.trim(),
                    Instant.ofEpochSecond(Long.parseLong(rawExpiresAt.trim())));
        } catch (NumberFormatException | java.time.DateTimeException e) {
            // 게이트웨이는 이런 값을 만들지 않는다 → 우회 요청이거나 설정 오류다. 어느 쪽이든 신원을 주지 않는다.
            log.warn("신원 헤더 형식 오류 — 인증하지 않는다. userId={}, expiresAt={}", rawUserId, rawExpiresAt);
            return null;
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
