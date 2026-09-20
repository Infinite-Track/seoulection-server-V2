package com.seoulection.gateway;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.GenericContainer;

/**
 * 게이트웨이 통합 테스트 인프라 — 토큰 검증용 Redis 하나.
 *
 * <p>Redis 가 필요한 이유: 게이트웨이가 {@code NimbusTokenVerifier} 로 요청마다 취소(블랙리스트)·세대를 본다(T038o).
 * 없으면 <b>유효한 토큰의 보호 요청이 전부 503</b> 이 된다(fail-closed). 토큰이 없거나 서명부터 틀린 요청은
 * Redis 에 닿기 전에 끝나므로, 그런 요청만 보내는 테스트는 이걸 import 하지 않아도 된다.
 *
 * <p>⚠️ Redis 용 Testcontainers 모듈은 없다(#15) — {@link GenericContainer} + {@code @ServiceConnection(name = "redis")}.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection(name = "redis")
    GenericContainer<?> redisContainer() {
        return new GenericContainer<>("redis:8").withExposedPorts(6379);
    }
}
