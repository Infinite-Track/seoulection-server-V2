package com.seoulection.admin;

import org.flywaydb.core.Flyway;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * 모든 {@code @SpringBootTest}가 공유하는 컨테이너 설정.
 *
 * <p><b>왜 클래스마다 {@code @Container}를 두지 않는가:</b> 앱이 Mongo와 Postgres <b>둘 다</b> 없으면 컨텍스트가
 * 아예 안 뜬다. 컨테이너를 테스트마다 선언하면 하나를 빠뜨린 새 테스트가 "내 코드 문제"처럼 보이는 컨텍스트 로딩
 * 실패로 죽는다. 여기 한 곳에 모아 {@code @Import}만 하면 그 실수가 불가능해지고, 컨텍스트 캐시도 공유된다.
 *
 * <p><b>Postgres 는 운영처럼 DB 가 둘이다</b>(skin·product, {@code AdminDataSourceConfig}). 각 DB 에 <b>스키마 주인의
 * Flyway 마이그레이션을 그대로</b> 적용하고(build.gradle.kts 의 processTestResources), Hibernate 는
 * {@code validate} 로 둔다 — 그래서 이 테스트들은 어드민의 매핑이 주인의 현재 스키마와 맞는지까지 증명한다.
 * ⚠️ {@code @ServiceConnection} 을 쓰지 않는다. 그건 {@code spring.datasource} 하나만 채우는데 여기는 쓰지 않는다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    // 컨텍스트가 DataSource 를 만들기 전에 스키마가 있어야 하므로(기동 시 성분 시드·JPA validate) 클래스 로딩 때 띄운다.
    public static final PostgreSQLContainer SKIN_DB = migrated(new PostgreSQLContainer("postgres:17"), "db/skin");
    public static final PostgreSQLContainer PRODUCT_DB = migrated(new PostgreSQLContainer("postgres:17"), "db/product");

    private static PostgreSQLContainer migrated(PostgreSQLContainer container, String location) {
        container.start();
        Flyway.configure()
                .dataSource(container.getJdbcUrl(), container.getUsername(), container.getPassword())
                .locations("classpath:" + location)
                .load()
                .migrate();
        return container;
    }

    @Bean
    @ServiceConnection
    MongoDBContainer mongoContainer() {
        // 🔴 mongo:8 은 리눅스 커널 6.19~7.0.13 에서 TCMalloc 문제로 스스로 기동을 멈춘다(MongoDB SERVER-121912).
        //    GitHub 러너 커널이 7.0 으로 오른 뒤(ubuntu24/20261018) CI 에서 컨테이너가 바로 꺼졌다. 테스트는 7.0 으로 고정한다.
        return new MongoDBContainer("mongo:7.0");
    }

    @Bean
    DynamicPropertyRegistrar postgresRegistrar() {
        return registry -> {
            register(registry, "skin", SKIN_DB);
            register(registry, "product", PRODUCT_DB);
            registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        };
    }

    private static void register(DynamicPropertyRegistry registry, String name, PostgreSQLContainer container) {
        registry.add("admin.datasource." + name + ".jdbc-url", container::getJdbcUrl);
        registry.add("admin.datasource." + name + ".username", container::getUsername);
        registry.add("admin.datasource." + name + ".password", container::getPassword);
    }
}
