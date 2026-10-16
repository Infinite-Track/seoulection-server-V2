package com.seoulection.identity.outbox;

import com.seoulection.identity.outbox.adapter.out.persistence.jdbc.JdbcOutboxRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

/**
 * 🔴 Flyway 를 끈 환경(identity 기본값)에 outbox 테이블이 없으면 <b>기동에서</b> 실패해야 한다 —
 * 그냥 뜨면 탈퇴가 전부 500 이 되는데 {@code ddl-auto=validate} 는 JDBC 전용 테이블을 보지 않아 아무도 모른다.
 */
class OutboxTableGuardTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final JdbcOutboxRepository repository = new JdbcOutboxRepository(jdbc);

    @Test
    @DisplayName("★ outbox_message 가 없으면 기동 실패 — 원인과 고치는 법을 알려 준다")
    void failsStartupWithoutTable() {
        given(jdbc.queryForObject(anyString(), eq(String.class))).willReturn(null);

        assertThatThrownBy(repository::afterPropertiesSet)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("outbox_message")
                .hasMessageContaining("SPRING_FLYWAY_ENABLED");
    }

    @Test
    @DisplayName("테이블이 있으면 통과한다")
    void passesWithTable() {
        given(jdbc.queryForObject(anyString(), eq(String.class))).willReturn("outbox_message");

        assertThatCode(repository::afterPropertiesSet).doesNotThrowAnyException();
    }
}
