package com.seoulection;

import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;
import java.util.Map;

/**
 * skin 통합 테스트용 인프라 — Postgres(리포트·설문, Flyway 가 스키마를 만들고 Hibernate 는 validate)·Mongo(분석 원본)·
 * Redis(분석 호출 한도·토큰)·Kafka(회원 탈퇴 이벤트). {@code @ServiceConnection} 이 접속 정보를 덮어쓴다.
 *
 * <p>⚠️ Redis 용 Testcontainers 모듈은 없다 — {@code GenericContainer} + {@code @ServiceConnection(name="redis")}(likely-mistakes #15).
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer("postgres:17");
    }

    @Bean
    @ServiceConnection
    MongoDBContainer mongoContainer() {
        // 🔴 mongo:8 은 리눅스 커널 6.19~7.0.13 에서 TCMalloc 문제로 스스로 기동을 멈춘다(MongoDB SERVER-121912).
        //    GitHub 러너 커널이 7.0 으로 오른 뒤(ubuntu24/20261018) CI 에서 컨테이너가 바로 꺼졌다. 테스트는 7.0 으로 고정한다.
        return new MongoDBContainer("mongo:7.0");
    }

    @Bean
    @ServiceConnection(name = "redis")
    GenericContainer<?> redisContainer() {
        return new GenericContainer<>("redis:8").withExposedPorts(6379);
    }

    /** 회원 탈퇴 이벤트 소비(userdeletion) 검증용. 운영과 같은 이미지({@code apache/kafka:4.3.1})를 쓴다. */
    @Bean
    @ServiceConnection
    KafkaContainer kafkaContainer() {
        return new KafkaContainer("apache/kafka:4.3.1");
    }

    /**
     * 구독할 토픽을 <b>리스너가 뜨기 전에</b> 만든다. 운영과 같이 자동 생성은 꺼져 있다. 토픽이 없어도 컨텍스트는 뜨지만
     * 리스너는 나중에 생긴 토픽을 메타데이터 갱신 때에야 잡아 테스트가 느리고 흔들린다. 리스너 컨테이너는 모든 싱글턴이
     * 만들어진 뒤에 시작하므로 이 빈이 먼저 돈다.
     */
    @Bean
    SubscribedTopics subscribedTopics(KafkaContainer kafka) throws Exception {
        try (Admin admin = Admin.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers()))) {
            admin.createTopics(List.of(
                    new NewTopic(SubscribedTopics.USER_DELETED, 3, (short) 1),
                    // 분석 완료 리스너는 기본 팩토리(missing-topics-fatal=true)라 토픽이 없으면 컨텍스트 자체가 안 뜬다.
                    new NewTopic(SubscribedTopics.ANALYSIS_COMPLETED, 3, (short) 1))).all().get();
        }
        return new SubscribedTopics();
    }

    public record SubscribedTopics() {
        public static final String USER_DELETED = "identity.user.deleted.v1";
        public static final String ANALYSIS_COMPLETED = "skin.analysis.completed.v1";
    }
}
