package com.seoulection.identity.config;

import com.seoulection.common.security.ApiResponseAuthenticationEntryPoint;
import com.seoulection.common.security.RequestIdentityFilter;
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
 * identity 서비스의 인증 <b>정책</b> — 무엇을 열어둘 것인가.
 *
 * <p>⚠️ 인증 <b>방식</b>(필터·토큰 검증)은 {@code platform/security} 가 제공한다. 이 파일은 서비스마다 다르다 —
 * 공개 경로 목록을 공통 라이브러리에 두면 한 서비스의 경로 추가가 다른 서비스에서도 열린다(research.md R13).
 *
 * <p><b>보호가 기본값이다.</b> 아래 목록에 없으면 토큰을 요구한다.
 */
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class IdentitySecurityConfig {

    private final RequestIdentityFilter requestIdentityFilter;
    private final ApiResponseAuthenticationEntryPoint authenticationEntryPoint;

    @Value("${app.cors.allowed-origins}")
    private List<String> allowedOrigins;

    @Bean
    SecurityFilterChain identityFilterChain(HttpSecurity http) throws Exception {
        return http
                // 토큰을 Authorization 헤더로 보내므로 쿠키가 없다 → CSRF 가 성립하지 않는다.
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(f -> f.disable())
                .httpBasic(b -> b.disable())
                .authorizeHttpRequests(auth -> auth
                        // 토큰을 받기 전에 부르는 경로
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/auth/signup",
                                "/api/v1/auth/login",
                                "/api/v1/auth/refresh",
                                "/api/v1/auth/google").permitAll()
                        // 약관 열람 — 가입 전에 읽을 수 있어야 한다
                        .requestMatchers(HttpMethod.GET, "/api/v1/legal/*").permitAll()
                        // 🔴 내부 전용 경로. 게이트웨이에 라우팅하지 않는다 —
                        //    외부에서 닿으면 임의 사용자의 동의 여부를 조회할 수 있다.
                        .requestMatchers("/internal/**").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(ex -> ex.authenticationEntryPoint(authenticationEntryPoint))
                .addFilterBefore(requestIdentityFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }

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
