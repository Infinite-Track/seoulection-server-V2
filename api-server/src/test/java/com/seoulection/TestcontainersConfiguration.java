package com.seoulection;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * 통합 테스트용 인프라(Postgres·Mongo·Redis)를 Docker 컨테이너로 임시 기동한다.
 *
 * <p>{@code @ServiceConnection}이 컨테이너의 접속정보(호스트·포트·DB명)를 Spring의
 * datasource/mongodb/redis 설정에 자동 주입해, {@code application.properties}의 localhost 설정을
 * 테스트 동안 덮어쓴다. 덕분에 테스트는 로컬에 떠 있는 DB가 아니라 격리된 컨테이너에 붙는다.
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
    MongoDBContainer mongoDbContainer() {
        return new MongoDBContainer("mongo:8");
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

    /**
     * 테스트 전용 스키마 정책: 매 실행 새로 만들고 종료 시 드롭(create-drop) → 격리·정합성.
     * 메인은 데이터 보존을 위해 update이므로, 여기서만 덮어쓴다.
     * (application.properties를 test 리소스로 가리지 않고 이 프로퍼티만 얹는다.)
     */
    @DynamicPropertySource
    static void testSchemaPolicy(DynamicPropertyRegistry registry) {
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
    }
}
