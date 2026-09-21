package com.seoulection.config;

import com.seoulection.configuration.security.ApiResponseAuthenticationEntryPoint;
import com.seoulection.configuration.security.ApiResponseErrorWriter;
import com.seoulection.configuration.security.ServiceKeyFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * 어드민 서비스의 인증 경계 — <b>여는 것은 {@code /internal/admin/**} 하나뿐이고, 그마저 서비스 키가 있어야 한다.</b>
 *
 * <p>두 겹이다: {@link ServiceKeyFilter} 가 {@code X-Service-Key} 없는 {@code /internal/**} 요청을 403 으로 막고,
 * 키가 있어도 아래에 적힌 경로만 열린다(나머지 401). 사용자 토큰·신원 헤더는 보지 않는다 — 이 서비스에는
 * 사용자 API 가 없다. 그래서 {@code RequestIdentityFilter} 를 체인에 넣지 않는다.
 *
 * <p>⚠️ 관리 포트 체인은 product-catalog 의 {@code SecurityConfig} 와 같은 규칙이다(포트로 매칭, 포트가 같으면 기동 실패).
 * 근거는 그쪽 주석 참조. 인증이 자동 설정으로 바뀌면 이 중복은 공통 모듈로 올라간다.
 */
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final ApiResponseAuthenticationEntryPoint authenticationEntryPoint;
    private final ApiResponseErrorWriter errorWriter;
    private final Environment environment;

    /** 비어 있으면 내부 API 가 전부 403 이다(ServiceKeyFilter, fail-closed). */
    @Value("${app.service-api-key:}")
    private String serviceApiKey;

    @Value("${server.port:8080}")
    private int serverPort;

    @Value("${management.server.port:-1}")
    private int configuredManagementPort;

    @Bean
    @Order(1)
    SecurityFilterChain managementSecurityFilterChain(HttpSecurity http) throws Exception {
        // 🔴 두 포트가 같으면 이 체인의 permitAll 이 앱 전체에 걸린다. 그 상태로 뜨느니 안 뜨는 게 낫다.
        if (configuredManagementPort > 0 && configuredManagementPort == serverPort) {
            throw new IllegalStateException(
                    "management.server.port와 server.port가 같다(" + serverPort + ")."
                            + " 관리 포트를 분리하지 않으면 관리 체인의 permitAll이 전 API에 적용된다.");
        }
        return http
                // 🔴 port > 0 검사를 빼지 말 것 — 관리 포트를 끄면(-1) 이 체인이 앱 요청 전체를 permitAll 한다.
                .securityMatcher(request -> {
                    int port = managementPort();
                    return port > 0 && request.getLocalPort() == port;
                })
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .build();
    }

    /** 관리 커넥터가 실제로 열린 포트. 랜덤 포트(0)에서는 설정값이 아니라 Boot 가 채운 값이 진짜다. */
    private int managementPort() {
        Integer actual = environment.getProperty("local.management.port", Integer.class);
        return actual != null ? actual : configuredManagementPort;
    }

    @Bean
    @Order(2)
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                // 쿠키를 쓰지 않는 서버 간 호출이다 → CSRF 가 성립하지 않는다.
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .authorizeHttpRequests(auth -> auth
                        // ⚠️ /internal/** 로 넓히지 말 것 — 보호가 기본값이다. 새 내부 API 는 여기 명시해야 열린다.
                        .requestMatchers("/internal/admin/**").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(ex -> ex.authenticationEntryPoint(authenticationEntryPoint))
                // 🔴 /internal/** 의 관문(키 검사). 빈이 아니라 여기서 만든다(ServiceKeyFilter 주석 참조).
                .addFilterBefore(new ServiceKeyFilter(serviceApiKey, errorWriter), UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
