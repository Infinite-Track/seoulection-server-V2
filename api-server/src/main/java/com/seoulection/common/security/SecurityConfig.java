package com.seoulection.common.security;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * 인증 경계의 <b>단일 진실</b> — 무엇이 공개이고 무엇이 보호인지가 오직 여기에만 적혀 있다.
 *
 * <p><b>보호가 기본값이다</b>({@code anyRequest().authenticated()}). 새 엔드포인트를 추가한 개발자가
 * 아무것도 하지 않아도 보호가 걸린다 — 빠뜨림이 노출로 이어지지 않게 하기 위함(FR-005).
 * 공개하려면 <b>명시적으로</b> 아래 목록에 넣어야 한다.
 *
 * <p>⚠️ Spring <b>Security 7</b>은 설정 DSL의 체이닝({@code http.csrf().disable()})이 제거됐다.
 * 람다 스타일로만 작성한다.
 */
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final ApiResponseAuthenticationEntryPoint authenticationEntryPoint;

    @Value("${app.cors.allowed-origins}")
    private List<String> allowedOrigins;

    @Value("${server.port:8080}")
    private int serverPort;

    @Value("${management.server.port:-1}")
    private int configuredManagementPort;

    private final Environment environment;

    /**
     * 관리 포트(actuator) 전용 체인 — {@code /actuator/health}·{@code /actuator/prometheus}를 연다.
     *
     * <p><b>왜 경로가 아니라 포트로 매칭하나:</b> 아래 메인 체인에
     * {@code requestMatchers("/actuator/**").permitAll()}을 넣으면 <b>앱 포트(8080)에서도 열린다</b> —
     * 그 포트는 Caddy가 인터넷에 프록시하는 포트다. 지표에는 엔드포인트 목록·힙·GC·커넥션풀이
     * 실리므로, 방어를 Caddyfile의 {@code handle} 블록 한 겹에만 기대게 된다.
     * 포트로 가르면 매칭 조건 자체가 "프록시가 닿지 않는 문"이 된다.
     *
     * <p>🔴 {@code port > 0} 검사를 빼지 말 것. 관리 포트를 끄면({@code -1}) {@code getLocalPort()}가
     * -1을 돌려주는 요청과 <b>우연히 같아져</b> 이 체인이 앱 요청 전체를 permitAll 하게 된다 —
     * 인증이 통째로 무력화되는데 <b>테스트는 초록불로 통과</b>한다(likely-mistakes #11과 같은 부류).
     */
    @Bean
    @Order(1)
    SecurityFilterChain managementSecurityFilterChain(HttpSecurity http) throws Exception {
        // 🔴 두 포트가 같으면 이 체인의 permitAll이 <b>앱 전체</b>에 걸린다. 그 상태로 뜨느니 안 뜨는 게 낫다
        //    (설정 한 줄이 전 API를 익명에 여는 경로라, 런타임에 발견되게 두면 늦는다).
        if (configuredManagementPort > 0 && configuredManagementPort == serverPort) {
            throw new IllegalStateException(
                    "management.server.port와 server.port가 같다(" + serverPort + ")."
                            + " 관리 포트를 분리하지 않으면 actuator가 인터넷에 노출되고,"
                            + " 관리 체인의 permitAll이 전 API에 적용된다.");
        }
        return http
                .securityMatcher(request -> {
                    int port = managementPort();
                    return port > 0 && request.getLocalPort() == port;
                })
                // 이 포트는 compose 네트워크 안에서 Prometheus와 컨테이너 healthcheck만 부른다.
                // 브라우저가 붙지 않으니 CSRF가 성립하지 않는다.
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .build();
    }

    /**
     * 관리 커넥터가 <b>실제로</b> 열린 포트.
     *
     * <p>설정값을 그대로 쓰면 {@code management.server.port=0}(랜덤 할당)에서 틀린다 — 설정값은 0인데
     * 실제 포트는 다른 값이라, 포트 비교가 영영 실패해 <b>지표가 401로 막힌다.</b> Boot가 관리 컨텍스트를
     * 띄운 뒤 채워 넣는 {@code local.management.port}가 그 경우의 진짜 값이므로 이쪽을 우선한다.
     * (운영은 고정 포트라 두 값이 같지만, 랜덤 포트를 쓰는 테스트가 이 차이를 잡아냈다.)
     */
    private int managementPort() {
        Integer actual = environment.getProperty("local.management.port", Integer.class);
        return actual != null ? actual : configuredManagementPort;
    }

    @Bean
    @Order(2)
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                // 토큰을 Authorization 헤더로 보내므로 쿠키가 없다 → 브라우저가 요청에 인증정보를
                // 자동 첨부하지 않는다 → CSRF 공격이 성립하지 않는다. 그래서 끈다.
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                // 서버는 로그인 상태를 기억하지 않는다. 세션을 아예 만들지 않는다(FR-023).
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // 폼 로그인·HTTP Basic은 우리 인증 방식이 아니다. 켜두면 Security 기본 로그인 페이지가 튀어나온다.
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .authorizeHttpRequests(auth -> auth
                        // ── 공개: 토큰을 받기 전에 부르는 것들 + 인증이 필요 없는 조회
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/auth/signup",
                                "/api/v1/auth/login",
                                "/api/v1/auth/refresh",
                                // 구글 로그인 — 토큰을 받기 전에 부르는 경로라 공개다.
                                // 인증은 요청 본문의 구글 ID 토큰 검증이 대신한다.
                                "/api/v1/auth/google",
                                // 비회원 "설문만" 추천 — 아래 POST /survey와 달리 공개해도 되는 이유는
                                // 답을 저장하지 않기 때문이다(ProductService.recommendForGuestSurvey).
                                // 이번 요청 안에서만 계산하고 끝 — 신원 없는 사람의 답이 서버에 남지 않는다.
                                // 남용은 IP 기준 rate limit으로 막는다(저장을 허용하는 대신 선택한 방어선).
                                "/api/v1/products/guest-recommend",
                                // 비회원 큐레이션 상세 — 같은 이유로 공개다. guest-recommend 응답에서
                                // 클라이언트가 이미 받은 매칭 정보를 그대로 되돌려 받아 계산할 뿐, 배치를
                                // 저장·조회하지 않는다(RecommendationProductDetailService.getGuestDetail).
                                "/api/v1/products/guest-recommend/detail").permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/home",
                                "/api/v1/products",
                                "/api/v1/products/*",
                                "/api/v1/legal/*",
                                // 설문 <b>문항</b>은 공개다 — 미가입 방문자가 가입 전에 설문 화면을 볼 수 있어야
                                // 광고 유입 흐름(설문 → 가입 → 촬영)이 성립한다. 문항은 관리자가 만든
                                // 마스터 데이터라 공개해도 잃을 것이 없다.
                                //
                                // ⚠️ <b>답변 제출(POST /survey)은 여기 없다 — 의도다.</b> 미가입 방문자의
                                // 답변은 서버에 저장하지 않는다(임신·수유·성분 알레르기가 포함되는데,
                                // 신원 없는 사람의 그런 기록을 보관할 실익이 없다). 클라이언트가 답변을
                                // 들고 있다가 가입·로그인 후 제출한다.
                                "/api/v1/survey/questions").permitAll()
                        // ── API 문서(springdoc). 토큰을 받기 전에 스펙을 읽을 수 있어야 Postman·Swagger UI가 쓸모 있다.
                        // ⚠️ 스펙은 엔드포인트·파라미터·스키마를 통째로 노출한다. 운영에서는
                        //    SPRINGDOC_ENABLED=false 로 꺼라(application.properties 주석 참조).
                        //    끄면 아래 경로는 404가 되므로 permitAll이 남아 있어도 여는 것이 없다.
                        .requestMatchers(
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html").permitAll()
                        // ⚠️ actuator는 여기 없다 — 2026-08-12부터 <b>관리 포트(9091)로 분리</b>됐고
                        //    위의 managementSecurityFilterChain이 그 포트에서만 연다.
                        //    이 체인이 보는 8080에는 actuator가 매핑조차 되지 않으므로 열 것이 없다.
                        // ── 그 외 전부 보호 (피부 분석·상품 추천·로그아웃 포함)
                        .anyRequest().authenticated())
                // 401 본문을 ApiResponse 형식으로 쓰게 한다. 이걸 빼면 Boot 기본 에러 JSON이 나간다.
                .exceptionHandling(ex -> ex.authenticationEntryPoint(authenticationEntryPoint))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    /**
     * 별도 프론트 오리진 허용. 오리진은 프로퍼티로 <b>명시</b>한다(와일드카드 금지).
     *
     * <p>쿠키를 쓰지 않으므로 {@code allowCredentials}는 켜지 않는다 — 켤 이유가 없고,
     * 켜는 순간 와일드카드 오리진이 곧바로 세션 탈취 표면이 된다.
     */
    private CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
