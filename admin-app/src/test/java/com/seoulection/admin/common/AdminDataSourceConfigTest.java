package com.seoulection.admin.common;

import com.seoulection.admin.TestcontainersConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/** 연동 예정 DB(identity·notification)는 주소가 있을 때만, 읽기 전용으로 생긴다. */
class AdminDataSourceConfigTest {

    @Nested
    @SpringBootTest
    @Import(TestcontainersConfiguration.class)
    @DisplayName("주소가 없으면")
    class WithoutAddress {

        @Autowired
        ApplicationContext context;

        @Test
        @DisplayName("연결을 만들지 않고 그대로 기동한다")
        void noBeans() {
            assertThat(context.containsBean("identityJdbcTemplate")).isFalse();
            assertThat(context.containsBean("notificationJdbcTemplate")).isFalse();
        }
    }

    @Nested
    @SpringBootTest
    @Import(TestcontainersConfiguration.class)
    @DisplayName("주소가 있으면")
    class WithAddress {

        // 아무 Postgres 면 된다 — 연결과 읽기 전용 여부만 본다.
        @DynamicPropertySource
        static void identityAndNotification(DynamicPropertyRegistry registry) {
            for (String name : new String[]{"identity", "notification"}) {
                registry.add("admin.datasource." + name + ".jdbc-url", TestcontainersConfiguration.SKIN_DB::getJdbcUrl);
                registry.add("admin.datasource." + name + ".username", TestcontainersConfiguration.SKIN_DB::getUsername);
                registry.add("admin.datasource." + name + ".password", TestcontainersConfiguration.SKIN_DB::getPassword);
            }
        }

        @Autowired
        ApplicationContext context;

        @Test
        @DisplayName("★ 읽기 전용으로 붙는다 — 인증 없는 앱이 회원 DB 에 쓰지 못하게")
        void readOnly() {
            for (String bean : new String[]{"identityJdbcTemplate", "notificationJdbcTemplate"}) {
                JdbcTemplate jdbc = context.getBean(bean, JdbcTemplate.class);
                assertThat(jdbc.queryForObject("show transaction_read_only", String.class)).as(bean).isEqualTo("on");
            }
        }
    }
}
