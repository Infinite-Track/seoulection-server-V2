package com.seoulection;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;
import java.util.Map;

/**
 * 통합 테스트용 인프라(Postgres·Redis·Kafka)를 Docker 컨테이너로 임시 기동한다.
 *
 * <p>{@code @ServiceConnection}이 컨테이너의 접속정보(호스트·포트·DB명)를 Spring의
 * datasource/redis 설정에 자동 주입해, {@code application.properties}의 localhost 설정을
 * 테스트 동안 덮어쓴다. 덕분에 테스트는 로컬에 떠 있는 DB가 아니라 격리된 컨테이너에 붙는다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer("postgres:17");
    }

    /**
     * Redis — 리프레시 토큰 보관 + 액세스 토큰 블랙리스트.
     *
     * <p><b>왜 전용 컨테이너 타입이 아니라 {@link GenericContainer}인가:</b> Testcontainers 2.0에는
     * Redis 모듈이 없다({@code org.testcontainers:testcontainers-redis}는 해석 실패). 그런데 Boot의
     * {@code RedisContainerConnectionDetailsFactory}가 {@code Container<?>}를 받아 <b>이미지 이름으로</b>
     * 매칭하므로, 평범한 GenericContainer로 충분하다. 서드파티 모듈을 끌어올 이유가 없다.
     * (근거: specs/002-jwt-auth/research.md R3)
     */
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
            admin.createTopics(List.of(new NewTopic(SubscribedTopics.USER_DELETED, 3, (short) 1))).all().get();
        }
        return new SubscribedTopics();
    }

    public record SubscribedTopics() {
        public static final String USER_DELETED = "identity.user.deleted.v1";
    }

    /**
     * 🔴 테스트는 <b>운영과 같은 방식</b>으로 스키마를 만든다 — Flyway가 만들고 Hibernate는 검사만 한다.
     * 이 저장소에서 마이그레이션이 맞는지 검증되는 <b>유일한 지점</b>이다.
     *
     * <p>예전에는 {@code create-drop}이었다. 그러면 스키마를 <b>엔티티에서</b> 만들게 되어
     * 테스트가 언제나 통과한다 — 마이그레이션이 틀려도 모른다. 실제로 그 구멍으로
     * 배포가 이틀간 실패했다(2026-08-09~10, 운영에만 남아 있던 CHECK 제약).
     *
     * <p>⚠️ <b>{@code update}로 되돌리지 말 것.</b> 로컬 기본값이 {@code update}인 것과 헷갈리기 쉬운데,
     * 여기서 {@code update}면 Flyway가 만든 스키마를 Hibernate가 덧칠해 어긋남을 덮어버린다.
     * 그러면 CI가 초록불인 채로 운영에서만 터지는 상태로 돌아간다.
     *
     * <p>동작: 빈 컨테이너 DB → Flyway가 {@code V1__product_baseline.sql} 실행 → Hibernate가 엔티티와 대조.
     *
     * <p>⚠️ {@code create-drop}이 아니므로 <b>컨텍스트를 공유하는 테스트 간에 데이터가 남는다.</b>
     * 고정 값(같은 이메일 등)에 의존하지 말고 실행마다 다른 값을 쓸 것.
     */
    @DynamicPropertySource
    static void testSchemaPolicy(DynamicPropertyRegistry registry) {
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }
}
