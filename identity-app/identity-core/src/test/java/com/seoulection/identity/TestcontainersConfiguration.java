package com.seoulection.identity;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * identity 는 관계형 저장소와 토큰 저장소만 쓴다 — Mongo(피부 원본)는 필요 없다.
 *
 * <p>⚠️ Redis 용 Testcontainers 모듈은 없다. {@code GenericContainer} + {@code @ServiceConnection(name="redis")}
 * 로 붙인다(likely-mistakes #15).
 *
 * <p>Kafka 는 탈퇴 이벤트 발행(outbox 릴레이) 검증용이다. 운영과 같은 이미지({@code apache/kafka:4.3.1})를 쓴다.
 * 컨테이너를 여기 모아 두어 모든 통합 테스트가 같은 컨텍스트 캐시를 공유한다(#16d) — 따로 두면 테스트마다 컨테이너가 다시 뜬다.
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

    @Bean
    @ServiceConnection
    KafkaContainer kafkaContainer() {
        return new KafkaContainer("apache/kafka:4.3.1");
    }
}
