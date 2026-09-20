package com.seoulection;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * 어드민 통합 테스트용 product-db. 스키마는 product-catalog 의 마이그레이션을 Flyway 로 그대로 적용한다
 * (build.gradle.kts 의 processTestResources, 테스트 클래스패스에만 Flyway 가 있다) — 운영에서 이 모듈은 Flyway 를 돌리지 않는다.
 *
 * <p>⚠️ MongoDB 컨테이너는 띄우지 않는다. Mongo 클라이언트는 첫 사용 때 연결하므로, Postgres 만 쓰는 테스트는 그대로 돈다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer("postgres:17");
    }
}
