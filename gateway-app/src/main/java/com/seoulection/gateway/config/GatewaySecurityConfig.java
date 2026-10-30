package com.seoulection.gateway.config;

import com.seoulection.gateway.adapter.in.filter.GatewayIdentityHeaderFilter;
import com.seoulection.configuration.security.ApiResponseAuthenticationEntryPoint;
import com.seoulection.configuration.security.RequestIdentityFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * 게이트웨이의 인가 규칙. <b>공개 목록은 {@code contracts/gateway-routes.md} 의 표를 그대로 옮긴 것이다.</b>
 *
 * <p>🔴 <b>여기가 보안 경계라고 생각하지 말 것.</b> 실제 경계는 각 서비스의 {@code SecurityConfig} 다
 * (불변조건 2). 이 목록이 틀려도(= 과하게 막아도) 서비스가 옳게 동작하고, 반대로 이 목록만 맞고
 * 서비스가 틀리면 그대로 뚫린다. <b>두 곳이 어긋나면 서비스 쪽이 옳다.</b>
 *
 * <p>⚠️ 그러므로 새 공개 경로를 여기에만 추가하는 것은 의미가 없고,
 * <b>서비스에만 추가하고 여기를 빠뜨리면</b> 그 경로가 게이트웨이에서 401 로 막힌다(증상: 서비스에
 * 직접 부르면 되는데 게이트웨이를 거치면 안 된다).
 *
 * <p><b>인증 방식은 여기서 정하지 않는다</b> — identity·api-server 와 같은 {@code configuration.security} 구현을 쓴다
 * ({@code app.auth.mode=token} 이라 {@code JwtAuthenticationFilter} 가 주입된다). 예전의 게이트웨이 전용
 * 검증기(서명·만료만)는 취소를 못 봐서, header 모드 서비스 앞에 두면 <b>로그아웃이 무효</b>가 된다(T038o).
 */
@Configuration
@RequiredArgsConstructor
public class GatewaySecurityConfig {

    /** token 모드 → {@code JwtAuthenticationFilter}(서명·만료·jti·블랙리스트·세대). */
    private final RequestIdentityFilter requestIdentityFilter;
    /** 401 본문은 하류와 바이트 단위로 같다(INV-4). 토큰 저장소 장애면 401 이 아니라 503 을 쓴다. */
    private final ApiResponseAuthenticationEntryPoint authenticationEntryPoint;
    private final Environment environment;

    @Value("${server.port:8080}")
    private int serverPort;

    @Value("${management.server.port:-1}")
    private int configuredManagementPort;

    /**
     * 관리 포트(actuator) 전용 체인 — {@code /actuator/health}·{@code /actuator/prometheus} 만 연다.
     * product-app 의 {@code SecurityConfig} 와 같은 방식이다.
     *
     * <p><b>왜 경로가 아니라 포트로 매칭하나:</b> 아래 체인에 {@code "/actuator/**"} 를 permitAll 하면
     * <b>앱 포트에서도 열린다</b> — 게이트웨이의 앱 포트는 인터넷에 열린 ALB 바로 뒤다.
     * 포트로 가르면 매칭 조건 자체가 "ALB 가 닿지 않는 문"이 된다.
     *
     * <p>🔴 {@code port > 0} 검사를 빼지 말 것. 관리 포트를 끄면({@code -1}) {@code getLocalPort()} 가
     * -1 인 요청과 우연히 같아져 이 체인이 <b>전 경로를 permitAll</b> 하게 된다.
     */
    @Bean
    @Order(1)
    SecurityFilterChain managementSecurityFilterChain(HttpSecurity http) throws Exception {
        // 🔴 두 포트가 같으면 이 체인의 permitAll 이 게이트웨이 전체에 걸린다 — 그 상태로 뜨느니 안 뜨는 게 낫다.
        if (configuredManagementPort > 0 && configuredManagementPort == serverPort) {
            throw new IllegalStateException(
                    "management.server.port와 server.port가 같다(" + serverPort + ")."
                            + " 관리 포트를 분리하지 않으면 actuator가 인터넷에 노출되고,"
                            + " 관리 체인의 permitAll이 전 경로에 적용된다.");
        }
        return http
                .securityMatcher(request -> {
                    int port = managementPort();
                    return port > 0 && request.getLocalPort() == port;
                })
                // 이 포트는 클러스터 안의 Prometheus 만 부른다(NetworkPolicy 가 monitoring 네임스페이스에만 연다).
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .build();
    }

    /** 관리 커넥터가 <b>실제로</b> 열린 포트 — {@code management.server.port=0}(랜덤) 이면 설정값이 아니라 이쪽이 맞다. */
    private int managementPort() {
        Integer actual = environment.getProperty("local.management.port", Integer.class);
        return actual != null ? actual : configuredManagementPort;
    }

    @Bean
    @Order(2)
    SecurityFilterChain gatewayFilterChain(HttpSecurity http) throws Exception {
        return http
                // 토큰을 Authorization 헤더로 보내므로 쿠키가 없다 → CSRF 가 성립하지 않는다.
                .csrf(csrf -> csrf.disable())
                // ⚠️ CORS 는 여기서 열지 않는다 — 프론트는 자기 서버의 rewrite 를 거쳐 오므로
                //    브라우저 입장에서 교차 오리진이 아니다(likely-mistakes #23b). 필요해지면
                //    그때 하류가 아니라 **게이트웨이 한 곳에서만** 연다.
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .authorizeHttpRequests(auth -> auth
                        // ── 토큰을 받기 전에 부르는 경로
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/auth/signup",
                                "/api/v1/auth/login",
                                "/api/v1/auth/refresh",
                                "/api/v1/auth/google",
                                "/api/v1/auth/apple",
                                // 비회원 추천 — 답변을 저장하지 않으므로 공개다.
                                "/api/v1/products/guest-recommend",
                                "/api/v1/products/guest-recommend/detail",
                                // 비회원 사진 추천 — 사진 지표는 브라우저가 들고 오고, 서버는 아무것도 저장하지 않는다.
                                "/api/v1/products/guest-photo-recommend",
                                // 데모 얼굴 추천 — /start 에서 고른 예시 얼굴 코드만으로 계산하고 저장하지 않는다(V20).
                                "/api/v1/products/guest-demo-recommend",
                                // 광고 유입 비회원의 일회성 사진 분석 — 저장하지 않는다. 저장(.../claim)은 보호 경로로 남긴다.
                                "/api/v1/skin/guest-analyze",
                                // 추천 피드백 — 비회원도 보낸다. 토큰이 유효하면 신원 헤더가 붙어 회원 피드백이 된다.
                                "/api/v1/feedback").permitAll()
                        // 🔴 아래 공개 패턴 "/api/v1/products/*" 에 걸리기 전에 먼저 막아야 한다(먼저 맞은 규칙이 이긴다).
                        //    개인 피부 리포트로 계산하는 목록이라 신원이 필요하다. 이 줄이 빠지면 for-you 가 공개 경로가 되어
                        //    토큰 없는 요청이 그대로 하류로 내려간다(하류가 401 을 주긴 하지만 인증 경계는 여기다).
                        .requestMatchers(HttpMethod.GET, "/api/v1/products/for-you").authenticated()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/home",
                                "/api/v1/products",
                                "/api/v1/products/*",
                                "/api/v1/legal/*",
                                // /start 의 데모 얼굴 목록 — 점수는 내려가지 않는다.
                                "/api/v1/demo-faces",
                                // 설문 **문항**만 공개다. 가입 전 설문 화면이 떠야 유입이 성립한다.
                                //
                                // 🔴 답변 제출(POST /api/v1/survey)은 여기 없다 — **의도된 것이다.**
                                //    미가입자의 임신·수유·성분 알레르기 답변을 저장하지 않기 위함이다.
                                //    이 구분을 뭉개면 그 의도가 조용히 깨진다.
                                "/api/v1/survey/questions").permitAll()
                        // ⚠️ springdoc(/v3/api-docs·/swagger-ui)은 여기 없다 — 게이트웨이는 스펙을 서빙하지
                        //    않는다. 문서가 필요하면 서비스에 직접 붙되, 운영에서는 꺼져 있다.
                        // ── 보호가 기본값. 새 경로가 아무 조치 없이 공개되어서는 안 된다(불변조건 1).
                        .anyRequest().authenticated())
                .exceptionHandling(ex -> ex.authenticationEntryPoint(authenticationEntryPoint))
                .addFilterBefore(requestIdentityFilter, UsernamePasswordAuthenticationFilter.class)
                // 🔴 신원 헤더 다시 쓰기(T038n) — 인가 **뒤**다: 들여보내기로 결정된 요청만 하류로 나간다.
                //    ⚠️ 빈으로 등록하지 않는다(서블릿 필터 자동 등록으로 체인 밖 경로가 생긴다) — 여기서만 만든다.
                .addFilterAfter(new GatewayIdentityHeaderFilter(), AuthorizationFilter.class)
                .build();
    }

}
