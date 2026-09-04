package com.seoulection.identity;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * identity 는 관계형 저장소와 토큰 저장소만 쓴다 — Mongo(피부 원본)는 필요 없다.
 *
 * <p>⚠️ Redis 용 Testcontainers 모듈은 없다. {@code GenericContainer} + {@code @ServiceConnection(name="redis")}
 * 로 붙인다(likely-mistakes #15).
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
