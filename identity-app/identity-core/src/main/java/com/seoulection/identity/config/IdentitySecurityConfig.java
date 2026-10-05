package com.seoulection.identity.config;

import com.seoulection.configuration.security.ApiResponseAuthenticationEntryPoint;
import com.seoulection.configuration.security.ApiResponseErrorWriter;
import com.seoulection.configuration.security.RequestIdentityFilter;
import com.seoulection.configuration.security.ServiceKeyFilter;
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
    private final ApiResponseErrorWriter errorWriter;

    @Value("${app.cors.allowed-origins}")
    private List<String> allowedOrigins;

    /** 내부 API 호출자가 보내야 하는 키. 비어 있으면 내부 API 가 전부 403 이다(ServiceKeyFilter, fail-closed). */
    @Value("${app.service-api-key:}")
    private String serviceApiKey;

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
                                "/api/v1/auth/google",
                                "/api/v1/auth/apple").permitAll()
                        // 약관 열람 — 가입 전에 읽을 수 있어야 한다
                        .requestMatchers(HttpMethod.GET, "/api/v1/legal/*").permitAll()
                        // 내부 전용 경로 — 사용자 토큰은 요구하지 않는다(부르는 쪽이 사용자가 아니라 서비스다).
                        // 🔴 대신 아래 ServiceKeyFilter 가 X-Service-Key 를 요구한다. 이 줄만 보고 "열려 있다"고
                        //    판단하지 말 것 — 2026-09-14 까지는 정말 열려 있어 동의한 사용자 목록이 누구에게나 나갔다.
                        //    게이트웨이에도 라우팅하지 않는다.
                        .requestMatchers("/internal/**").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(ex -> ex.authenticationEntryPoint(authenticationEntryPoint))
                // 🔴 /internal/** 의 관문. 빈이 아니라 여기서 만든다 — configuration.security 를 스캔하는 다른 서비스에
                //    조용히 걸리지 않게(ServiceKeyFilter 주석 참조).
                .addFilterBefore(new ServiceKeyFilter(serviceApiKey, errorWriter), UsernamePasswordAuthenticationFilter.class)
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
