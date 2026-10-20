package com.seoulection.admin.common;

import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.orm.jpa.JpaTransactionManager;

import javax.sql.DataSource;

/**
 * 어드민이 붙는 Postgres 들. V2 는 서비스(스키마 주인)마다 DB 가 따로라 어드민은 DB 하나로 다 못 본다.
 *
 * <table>
 *   <tr><th>DB</th><th>무엇</th><th>접근</th></tr>
 *   <tr><td>skin</td><td>설문·피부 점수 정책</td><td>JPA (Boot 자동 설정) — {@code @Primary} DataSource</td></tr>
 *   <tr><td>product</td><td>성분 카탈로그·트렌딩·판매 링크</td><td>JdbcTemplate — {@code @Primary} JdbcTemplate</td></tr>
 *   <tr><td>identity·notification</td><td>연동 예정</td><td>주소가 있을 때만 생긴다. 읽기 전용</td></tr>
 * </table>
 *
 * <p><b>왜 "Primary" 가 둘로 갈리는가:</b> 옮겨 오기 전의 코드를 고치지 않기 위해서다. JPA 자동 설정은 Primary
 * DataSource(skin) 하나에 붙고, JDBC 리포지토리들은 타입으로 {@code JdbcTemplate} 을 받아 product 를 쓴다.
 *
 * <p>🔴 <b>product 쪽 쓰기에는 {@code @Transactional(PRODUCT_TX)} 를 명시할 것.</b> 이름 없는 {@code @Transactional} 은
 * Primary 트랜잭션 매니저(skin 의 JPA)를 잡는다 — 그러면 product 의 SQL 은 트랜잭션 밖에서 한 줄씩 커밋되고,
 * 중간에 실패해도 앞의 쓰기가 롤백되지 않는다. 컴파일도 기동도 테스트도 통과하는 종류의 실수다.
 *
 * <p>⚠️ 스키마는 각 주인의 Flyway 가 만든다. 여기는 {@code ddl-auto=none} 소비자다(likely-mistakes #16c).
 */
@Configuration(proxyBeanMethods = false)
public class AdminDataSourceConfig {

    /** product-db 쓰기에 붙이는 트랜잭션 매니저 이름. */
    public static final String PRODUCT_TX = "productTransactionManager";

    // ── skin: JPA ─────────────────────────────────────────────────────────

    @Bean
    @Primary
    @ConfigurationProperties("admin.datasource.skin")
    public HikariDataSource skinDataSource() {
        return DataSourceBuilder.create().type(HikariDataSource.class).build();
    }

    /**
     * JPA 트랜잭션 매니저. 아래 product 매니저를 정의하는 순간 Boot 의 자동 설정이 물러나므로 직접 둔다.
     * ⚠️ 이름이 {@code transactionManager} 여야 한다 — Spring Data JPA 리포지토리가 이 이름으로 찾는다.
     */
    @Bean
    @Primary
    public JpaTransactionManager transactionManager(EntityManagerFactory entityManagerFactory) {
        return new JpaTransactionManager(entityManagerFactory);
    }

    // ── product: JdbcTemplate ─────────────────────────────────────────────

    @Bean
    @ConfigurationProperties("admin.datasource.product")
    public HikariDataSource productDataSource() {
        return DataSourceBuilder.create().type(HikariDataSource.class).build();
    }

    @Bean
    @Primary
    public JdbcTemplate productJdbcTemplate(@Qualifier("productDataSource") DataSource dataSource) {
        return new JdbcTemplate(dataSource);
    }

    @Bean(PRODUCT_TX)
    public DataSourceTransactionManager productTransactionManager(@Qualifier("productDataSource") DataSource dataSource) {
        return new DataSourceTransactionManager(dataSource);
    }

    // ── identity·notification: 연동 예정 ─────────────────────────────────
    //
    // 주소(IDENTITY_DATASOURCE_URL·NOTIFICATION_DATASOURCE_URL)가 비면 빈 자체가 없다 → 지금은 그냥 기동한다.
    // 커넥션 풀은 처음 쓸 때 연결하므로, 주소가 있어도 쓰는 코드가 생기기 전에는 접속하지 않는다.
    // 🔴 읽기 전용으로 둔다(application.yml 의 connection-init-sql). 이 앱에는 인증이 없고 identity 에는 회원 개인정보가 있다 —
    //    쓰기가 필요해지면 어드민 인증을 먼저 붙이고, 운영에서는 DB 쪽에도 읽기 전용 계정을 줄 것.
    // ⚠️ 쓰는 쪽은 @Qualifier("identityJdbcTemplate") 로 받는다. 타입으로만 받으면 Primary(product)가 들어온다.

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnExpression("!'${admin.datasource.identity.jdbc-url:}'.isBlank()")
    static class IdentityDataSourceConfig {

        @Bean
        @ConfigurationProperties("admin.datasource.identity")
        HikariDataSource identityDataSource() {
            return DataSourceBuilder.create().type(HikariDataSource.class).build();
        }

        @Bean
        JdbcTemplate identityJdbcTemplate(@Qualifier("identityDataSource") DataSource dataSource) {
            return new JdbcTemplate(dataSource);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnExpression("!'${admin.datasource.notification.jdbc-url:}'.isBlank()")
    static class NotificationDataSourceConfig {

        @Bean
        @ConfigurationProperties("admin.datasource.notification")
        HikariDataSource notificationDataSource() {
            return DataSourceBuilder.create().type(HikariDataSource.class).build();
        }

        @Bean
        JdbcTemplate notificationJdbcTemplate(@Qualifier("notificationDataSource") DataSource dataSource) {
            return new JdbcTemplate(dataSource);
        }
    }
}
