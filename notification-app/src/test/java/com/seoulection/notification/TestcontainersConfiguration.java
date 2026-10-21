package com.seoulection.notification;

import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;
import java.util.Map;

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

    /** 회원 탈퇴·피부분석 만료 이벤트 소비 검증용. 운영과 같은 이미지({@code apache/kafka:4.3.1})를 쓴다. */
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
                    new NewTopic(SubscribedTopics.SKIN_ANALYSIS_EXPIRED, 3, (short) 1))).all().get();
        }
        return new SubscribedTopics();
    }

    public record SubscribedTopics() {
        public static final String USER_DELETED = "identity.user.deleted.v1";
        public static final String SKIN_ANALYSIS_EXPIRED = "skin.analysis.expired.v1";
    }
}
