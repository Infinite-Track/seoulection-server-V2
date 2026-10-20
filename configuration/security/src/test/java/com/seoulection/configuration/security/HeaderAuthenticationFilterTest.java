package com.seoulection.configuration.security;

import com.seoulection.common.logging.RequestLogKeys;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 게이트웨이가 붙인 신원 헤더를 읽는 필터.
 *
 * <p>🔴 이 필터는 헤더를 <b>검증 없이 믿는다</b>. 그래서 여기서 검증할 것은 "믿을지 말지의 경계"다 —
 * 어떤 입력에서 주체를 만들고 어떤 입력에서 만들지 <b>않는가</b>.
 */
class HeaderAuthenticationFilterTest {

    private static final long USER_ID = 42L;
    private static final String TOKEN_ID = "3f1c8a0e-token";
    private static final Instant EXPIRES_AT = Instant.now().plusSeconds(1800);

    private final HeaderAuthenticationFilter filter = new HeaderAuthenticationFilter();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    @Test
    @DisplayName("세 헤더가 모두 있으면 요청 주체가 복원된다")
    void restoresIdentity() throws Exception {
        MockHttpServletRequest request = requestWith(
                String.valueOf(USER_ID), TOKEN_ID, String.valueOf(EXPIRES_AT.getEpochSecond()));

        doFilter(request);

        AuthenticatedUser user = principal();
        assertThat(user).isNotNull();
        assertThat(user.userId()).isEqualTo(USER_ID);
        assertThat(user.tokenId()).isEqualTo(TOKEN_ID);
        // 초 단위로 실어 나르므로 초 단위까지만 일치한다
        assertThat(user.expiresAt().getEpochSecond()).isEqualTo(EXPIRES_AT.getEpochSecond());
    }

    @Test
    @DisplayName("신원을 복원하면 userId 를 MDC 에 남긴다 — 요청 로그 줄에 붙는다(V1 #75)")
    void putsUserIdIntoMdc() throws Exception {
        doFilter(requestWith(String.valueOf(USER_ID), TOKEN_ID, String.valueOf(EXPIRES_AT.getEpochSecond())));

        assertThat(MDC.get(RequestLogKeys.USER_ID)).isEqualTo(String.valueOf(USER_ID));
    }

    @Test
    @DisplayName("★ 복원한 신원을 요청 속성에도 남긴다 — SSE 완료(ASYNC 디스패치)에서 Security 가 다시 읽는다")
    void savesIdentityForLaterDispatches() throws Exception {
        MockHttpServletRequest request = requestWith(
                String.valueOf(USER_ID), TOKEN_ID, String.valueOf(EXPIRES_AT.getEpochSecond()));

        doFilter(request);
        SecurityContextHolder.clearContext(); // 디스패치가 끝나면 스레드의 컨텍스트는 비워진다

        Authentication saved = new RequestAttributeSecurityContextRepository()
                .loadDeferredContext(request).get().getAuthentication();
        assertThat(saved).isNotNull();
        assertThat(((AuthenticatedUser) saved.getPrincipal()).userId()).isEqualTo(USER_ID);
    }

    @Test
    @DisplayName("신원을 못 읽으면 MDC 에 userId 를 남기지 않는다")
    void noUserIdInMdcWithoutIdentity() throws Exception {
        doFilter(requestWith(String.valueOf(USER_ID), null, String.valueOf(EXPIRES_AT.getEpochSecond())));

        assertThat(MDC.get(RequestLogKeys.USER_ID)).isNull();
    }

    @Test
    @DisplayName("헤더가 하나도 없으면 인증하지 않는다 — 공개 엔드포인트가 이 경로로 온다")
    void noHeadersMeansNoIdentity() throws Exception {
        doFilter(new MockHttpServletRequest());

        assertThat(principal()).isNull();
    }

    @Test
    @DisplayName("★ 사용자 식별자만 있고 토큰 식별자가 없으면 인증하지 않는다 — 로그아웃 불가능한 주체를 만들지 않는다")
    void partialHeadersAreRejected() throws Exception {
        doFilter(requestWith(String.valueOf(USER_ID), null, String.valueOf(EXPIRES_AT.getEpochSecond())));

        assertThat(principal()).isNull();
    }

    @Test
    @DisplayName("★ 사용자 식별자가 숫자가 아니면 인증하지 않는다 — 게이트웨이는 이런 값을 만들지 않는다")
    void malformedUserIdIsRejected() throws Exception {
        doFilter(requestWith("' OR 1=1", TOKEN_ID, String.valueOf(EXPIRES_AT.getEpochSecond())));

        assertThat(principal()).isNull();
    }

    @Test
    @DisplayName("★ 만료 시각이 숫자가 아니면 인증하지 않는다")
    void malformedExpiryIsRejected() throws Exception {
        doFilter(requestWith(String.valueOf(USER_ID), TOKEN_ID, "not-a-number"));

        assertThat(principal()).isNull();
    }

    @Test
    @DisplayName("빈 문자열 헤더는 없는 것과 같이 취급한다")
    void blankHeadersAreRejected() throws Exception {
        doFilter(requestWith("  ", TOKEN_ID, String.valueOf(EXPIRES_AT.getEpochSecond())));

        assertThat(principal()).isNull();
    }

    @Test
    @DisplayName("신원을 못 읽어도 요청은 체인을 계속 탄다 — 거부는 authorizeHttpRequests 가 한다")
    void alwaysContinuesTheChain() throws Exception {
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isNotNull();
    }

    private MockHttpServletRequest requestWith(String userId, String tokenId, String expiresAt) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (userId != null) request.addHeader(AuthenticationHeaders.USER_ID, userId);
        if (tokenId != null) request.addHeader(AuthenticationHeaders.TOKEN_ID, tokenId);
        if (expiresAt != null) request.addHeader(AuthenticationHeaders.TOKEN_EXPIRES_AT, expiresAt);
        return request;
    }

    private void doFilter(MockHttpServletRequest request) throws Exception {
        FilterChain chain = new MockFilterChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);
    }

    private AuthenticatedUser principal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? null : (AuthenticatedUser) authentication.getPrincipal();
    }
}
