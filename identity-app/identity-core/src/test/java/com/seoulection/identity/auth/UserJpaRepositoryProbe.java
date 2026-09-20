package com.seoulection.identity.auth;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;

/**
 * {@code updated_at} 은 도메인({@code User})에 없는 값이라 리포지토리로는 읽을 수 없다.
 * 자동 기록이 <b>실제로 DB에 들어갔는지</b> 확인하려면 컬럼을 직접 읽어야 한다.
 *
 * <p>⚠️ {@code EntityManager} 로 읽지 않는다 — 트랜잭션 밖에서 flush 를 못 해
 * "No EntityManager with actual transaction" 으로 실패한다(2026-09-01 실측).
 * JDBC 로 <b>커밋된 값</b>을 직접 읽는 것이 이 검증의 목적에도 더 맞다.
 */
@Component
public class UserJpaRepositoryProbe {

    private final JdbcTemplate jdbcTemplate;

    public UserJpaRepositoryProbe(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Instant updatedAtOf(Long userId) {
        Timestamp value = jdbcTemplate.queryForObject(
                "select updated_at from users where id = ?", Timestamp.class, userId);
        return value == null ? null : value.toInstant();
    }
}
