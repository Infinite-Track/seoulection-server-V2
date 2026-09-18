package com.seoulection.notification.config;

import com.seoulection.configuration.security.ApiResponseAuthenticationEntryPoint;
import com.seoulection.configuration.security.ApiResponseErrorWriter;
import com.seoulection.configuration.security.RequestIdentityFilter;
import com.seoulection.configuration.security.ServiceKeyFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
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
 * 이 서비스의 인증 <b>정책</b> — 무엇을 열어둘 것인가(research.md R13).
 *
 * <p>🔴 <b>공개 경로가 하나도 없다.</b> 알림은 전부 "내 것"이라 신원 없이 부를 수 있는 게 없다.
 * 새 엔드포인트를 추가해도 아무 조치 없이 보호된다.
 *
 * <p>예외는 관리자 API({@code /internal/v1/admin/**}, notification-admin) 하나다 — 사용자 신원 대신
 * {@code ServiceKeyFilter} 가 {@code X-Service-Key} 를 요구한다.
 */
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class NotificationSecurityConfig {

    private final RequestIdentityFilter requestIdentityFilter;
    private final ApiResponseAuthenticationEntryPoint authenticationEntryPoint;
    private final ApiResponseErrorWriter errorWriter;

    /** 관리자 API 호출자(백오피스)가 보내야 하는 키. 비어 있으면 관리자 API 가 전부 403 이다(fail-closed). */
    @Value("${app.service-api-key:}")
    private String serviceApiKey;

    @Value("${app.cors.allowed-origins}")
    private List<String> allowedOrigins;

    @Bean
    SecurityFilterChain notificationFilterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(f -> f.disable())
                .httpBasic(b -> b.disable())
                .authorizeHttpRequests(auth -> auth
                        // 두 겹이다: 키가 없으면 ServiceKeyFilter 가 여기 오기 전에 403, 키가 있어도 이 경로만 열린다.
                        // ⚠️ /internal/** 로 넓히지 말 것 — 새 내부 API 는 여기에 명시적으로 추가해야 열린다.
                        .requestMatchers("/internal/v1/admin/**").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(ex -> ex.authenticationEntryPoint(authenticationEntryPoint))
                // 🔴 빈이 아니라 여기서 만든다 — configuration.security 를 스캔하는 다른 서비스에 조용히 걸리지 않게(ServiceKeyFilter 주석).
                .addFilterBefore(new ServiceKeyFilter(serviceApiKey, errorWriter), UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(requestIdentityFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    private CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
