package com.seoulection.config;

// ⚠️ 이 클래스는 platform/security 로 가지 않는다 — 공개 경로 목록과 CORS 오리진은
//    **서비스마다 다르다**. platform 에 두면 모든 서비스가 같은 경로 목록을 공유하게 된다.
//    platform/security 가 제공하는 것은 "어떻게 인증하는가"이고, 여기가 정하는 것은
//    "무엇을 열어둘 것인가"다.
import com.seoulection.configuration.security.ApiResponseAuthenticationEntryPoint;
import com.seoulection.configuration.security.ApiResponseErrorWriter;
import com.seoulection.configuration.security.RequestIdentityFilter;
import com.seoulection.configuration.security.ServiceKeyFilter;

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

    /** 토큰 모드면 JwtAuthenticationFilter, 헤더 모드면 HeaderAuthenticationFilter 가 주입된다. */
    private final RequestIdentityFilter requestIdentityFilter;
    private final ApiResponseAuthenticationEntryPoint authenticationEntryPoint;
    private final ApiResponseErrorWriter errorWriter;

    /** 내부 API(/internal/**) 호출자가 보내야 하는 키. 비어 있으면 내부 API 가 전부 403 이다(ServiceKeyFilter, fail-closed). */
    @Value("${app.service-api-key:}")
    private String serviceApiKey;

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
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/v1/products/recommendation-candidates").permitAll().anyRequest().permitAll())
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
                        .requestMatchers("/api/v1/products/recommendation-candidates").permitAll()
                        // ── 서비스 간 내부 API. 사용자 토큰은 요구하지 않지만 **아래 ServiceKeyFilter 가 X-Service-Key 를 요구한다.**
                        //    두 겹이다: 키가 없으면 여기 오기 전에 403, 키가 있어도 여기 적힌 경로·메서드만 열린다(나머지 401).
                        //    게이트웨이는 /internal 을 라우팅하지 않는다.
                        // ⚠️ /internal/admin/** 는 여기 없다 — 어드민 API 는 product-admin(별도 프로세스)이 연다.
                        // notification-app 의 신규 상품 피드(contracts/notification-feeds.md).
                        // ⚠️ /internal/** 로 넓히지 말 것 — 경로 하나·메서드 하나만 연다. 새 내부 API 는
                        //    여기에 명시적으로 추가해야 열린다(보호가 기본값인 원칙 그대로).
                        .requestMatchers(HttpMethod.GET, "/internal/v1/products/created-after").permitAll()
                        // recommendation-app 의 "For Your Skin" 정렬이 쓰는 목록(서비스 키 필수 — 위 ServiceKeyFilter).
                        .requestMatchers(HttpMethod.GET, "/internal/v1/products/catalog-items").permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/home", "/api/v1/products", "/api/v1/products/*").permitAll()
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
                        // ── 그 외 전부 보호 (좋아요·상품 행동 이벤트 포함)
                        .anyRequest().authenticated())
                // 401 본문을 ApiResponse 형식으로 쓰게 한다. 이걸 빼면 Boot 기본 에러 JSON이 나간다.
                .exceptionHandling(ex -> ex.authenticationEntryPoint(authenticationEntryPoint))
                // 🔴 /internal/** 의 관문(키 검사). 빈이 아니라 여기서 만든다 — configuration.security 를 스캔하는 다른 서비스에
                //    조용히 걸리지 않게(ServiceKeyFilter 주석 참조). 컨트롤러마다 복사하던 키 검사를 대신한다.
                .addFilterBefore(new ServiceKeyFilter(serviceApiKey, errorWriter), UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(requestIdentityFilter, UsernamePasswordAuthenticationFilter.class)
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
