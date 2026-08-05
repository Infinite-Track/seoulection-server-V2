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
    private final ApiResponseAccessDeniedHandler accessDeniedHandler;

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
                                // 게스트 토큰 발급 — 토큰을 받기 위한 입구라 토큰을 요구할 수 없다.
                                // ⚠️ 이 경로가 열리는 순간 미가입 상태로 피부 분석(유료 외부 API)에
                                //    닿을 수 있게 된다. 발급 남용 차단(rate limit)은 아직 없다.
                                "/api/v1/auth/guest").permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/home",
                                "/api/v1/products",
                                "/api/v1/products/*",
                                // 설문 문항은 <b>설문 화면을 그리기 위해</b> 필요하다. 광고 링크로 들어온
                                // 방문자가 게스트 토큰을 받기 전에도 화면이 떠야 하므로 공개다.
                                // (담긴 내용은 관리자가 작성한 문항·선택지 문구뿐이라 공개해도 잃을 게 없다.)
                                "/api/v1/survey/questions").permitAll()
                        // ── API 문서(springdoc). 토큰을 받기 전에 스펙을 읽을 수 있어야 Postman·Swagger UI가 쓸모 있다.
                        // ⚠️ 스펙은 엔드포인트·파라미터·스키마를 통째로 노출한다. 운영에서는
                        //    SPRINGDOC_ENABLED=false 로 꺼라(application.properties 주석 참조).
                        //    끄면 아래 경로는 404가 되므로 permitAll이 남아 있어도 여는 것이 없다.
                        .requestMatchers(
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html").permitAll()
                        // ── 게스트 허용: 광고 유입 흐름(설문 → 피부 분석 → 추천)에 필요한 것만.
                        //    ⚠️ 이 목록을 넓히기 전에 "미가입자에게 줘도 되는가"를 먼저 답할 것.
                        //    좋아요·추천 이력·마이페이지는 <b>계정에 귀속되는 자산</b>이라 여기 없다.
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/survey",
                                "/api/v1/skin/analyze",
                                "/api/v1/products/recommend")
                        .hasAnyRole(UserRole.GUEST.name(), UserRole.USER.name())
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/survey/me",
                                "/api/v1/skin/me")
                        .hasAnyRole(UserRole.GUEST.name(), UserRole.USER.name())
                        // ── 그 외 전부 <b>정식 사용자 전용</b>.
                        //    기본값이 authenticated()가 아니라 hasRole("USER")인 것이 핵심이다 —
                        //    새 엔드포인트를 추가한 개발자가 아무것도 하지 않아도 게스트에게 닫힌다.
                        //    (authenticated()로 두면 게스트 토큰도 "인증됨"이라 전부 통과한다.)
                        .anyRequest().hasRole(UserRole.USER.name()))
                // 401·403 본문을 ApiResponse 형식으로 쓰게 한다. 이걸 빼면 Boot 기본 에러 JSON이 나간다.
                // (필터 구역이라 GlobalExceptionHandler가 닿지 못한다.)
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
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
