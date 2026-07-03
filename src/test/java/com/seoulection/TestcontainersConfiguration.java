package com.seoulection;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * 통합 테스트용 인프라(Postgres·Mongo)를 Docker 컨테이너로 임시 기동한다.
 *
 * <p>{@code @ServiceConnection}이 컨테이너의 접속정보(호스트·포트·DB명)를 Spring의
 * datasource/mongodb 설정에 자동 주입해, {@code application.properties}의 localhost 설정을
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
     * 테스트 전용 스키마 정책: 매 실행 새로 만들고 종료 시 드롭(create-drop) → 격리·정합성.
     * 메인은 데이터 보존을 위해 update이므로, 여기서만 덮어쓴다.
     * (application.properties를 test 리소스로 가리지 않고 이 프로퍼티만 얹는다.)
     */
    @DynamicPropertySource
    static void testSchemaPolicy(DynamicPropertyRegistry registry) {
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
    }
}
