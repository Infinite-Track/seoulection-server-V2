package com.seoulection.common.security;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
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

    @Bean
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
                        // ── 컨테이너 healthcheck·배포 판정용. GET /actuator/health <b>하나만</b> 연다.
                        // 🔴 이 줄이 없으면 healthcheck가 401을 받아 컨테이너가 영영 unhealthy가 되고,
                        //    deploy.sh의 up -d --wait이 실패해 <b>앱은 멀쩡한데 배포가 롤백된다.</b>
                        // ⚠️ 열리는 것은 {"status":"UP"} 한 줄뿐이다(show-details=never).
                        //    나머지 actuator 경로는 여기 없으므로 인증이 필요하고, 외부에서는 Caddy가 404로 막는다.
                        .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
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
