package com.seoulection.notification;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * 이 서비스의 통합 테스트 인프라 — 자기 관계형 저장소(Postgres)와 토큰 검증용 Redis.
 *
 * <p>Redis 가 필요한 이유: 토큰 모드라 {@code NimbusTokenVerifier} 가 요청마다 취소(블랙리스트)·세대를 Redis 에서 본다.
 * 없으면 보호 요청이 전부 503 이 된다(fail-closed).
 *
 * <p>⚠️ Redis 용 Testcontainers 모듈은 없다(#15) — {@link GenericContainer} + {@code @ServiceConnection(name = "redis")}.
 * Boot 의 연결 팩토리가 이미지 이름으로 매칭한다.
 *
 * <p>스키마는 운영과 같이 Flyway 가 만들고 Hibernate 는 검사만 한다({@code ddl-auto=validate} 가 main 설정에 있다, #26).
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer("postgres:17");
    }

    @Bean
    @ServiceConnection(name = "redis")
    GenericContainer<?> redisContainer() {
        return new GenericContainer<>("redis:8").withExposedPorts(6379);
    }
}
