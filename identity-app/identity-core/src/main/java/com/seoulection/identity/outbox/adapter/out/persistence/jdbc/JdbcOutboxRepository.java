package com.seoulection.identity.outbox.adapter.out.persistence.jdbc;

import com.seoulection.identity.outbox.application.port.out.OutboxRepository;
import com.seoulection.identity.outbox.domain.model.OutboxEntry;
import com.seoulection.identity.outbox.domain.model.PendingMessage;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

/**
 * outbox 저장소. JPA 가 아니라 JDBC 인 이유: 잠금 조회({@code FOR UPDATE SKIP LOCKED})를 그대로 쓰기 위해서다.
 * JdbcTemplate 은 JPA 트랜잭션 매니저와 같은 커넥션을 쓰므로 탈퇴(JPA)와 한 트랜잭션에 묶인다.
 *
 * <p>⚠️ {@code Instant} 는 {@code Timestamp.from} 으로 넘긴다 — 그대로 넘기면 {@code bad SQL grammar}(likely-mistakes #34).
 *
 * <h2>🔴 테이블이 없으면 기동을 실패시킨다</h2>
 * identity 는 Flyway 가 기본으로 꺼져 있다({@code SPRING_FLYWAY_ENABLED:false} — 운영 DB 를 api-server 와 공유 중).
 * 그런 환경에는 {@code V4__outbox_message.sql} 이 적용되지 않는데, {@code ddl-auto=validate} 는 JPA 엔티티만 보므로
 * JDBC 로만 쓰는 이 테이블이 없어도 <b>기동이 통과한다.</b> 그러면 탈퇴가 전부 500(트랜잭션째 롤백)이 되고 릴레이가
 * 1초마다 실패 로그를 쌓는다. 배포 시점에 드러나도록 여기서 확인한다(2026-10-15 코드 리뷰).
 */
@Repository
@RequiredArgsConstructor
public class JdbcOutboxRepository implements OutboxRepository, InitializingBean {

    private static final int MAX_ERROR_LENGTH = 1000;

    private final JdbcTemplate jdbc;

    /** Boot 는 Flyway 마이그레이션을 JdbcTemplate 보다 먼저 끝내므로, Flyway 가 켜진 환경에서는 여기서 테이블이 이미 있다. */
    @Override
    public void afterPropertiesSet() {
        if (jdbc.queryForObject("select to_regclass('outbox_message')::text", String.class) == null) {
            throw new IllegalStateException("outbox_message 테이블이 없다 — 회원 탈퇴가 전부 실패한다. "
                    + "SPRING_FLYWAY_ENABLED=true 로 켜거나 V4__outbox_message.sql 을 이 DB 에 적용할 것");
        }
    }

    @Override
    public void append(OutboxEntry entry) {
        jdbc.update("""
                insert into outbox_message (event_id, event_type, topic, message_key, payload, occurred_at)
                values (?, ?, ?, ?, ?, ?)""",
                entry.eventId(), entry.eventType(), entry.topic(), entry.messageKey(), entry.payload(),
                Timestamp.from(entry.occurredAt()));
    }

    /** {@code SKIP LOCKED}: 인스턴스가 여럿이어도 같은 행을 두 곳이 동시에 보내지 않는다(서로 기다리지도 않는다). */
    @Override
    public List<PendingMessage> lockPending(int limit) {
        return jdbc.query("""
                select id, topic, message_key, payload from outbox_message
                where published_at is null
                order by id
                limit ?
                for update skip locked""",
                (rs, i) -> new PendingMessage(rs.getLong("id"), rs.getString("topic"),
                        rs.getString("message_key"), rs.getString("payload")),
                limit);
    }

    @Override
    public void markPublished(long id, Instant publishedAt) {
        jdbc.update("update outbox_message set published_at = ?, attempts = attempts + 1, last_error = null where id = ?",
                Timestamp.from(publishedAt), id);
    }

    @Override
    public void markFailed(long id, String error) {
        String truncated = error.length() > MAX_ERROR_LENGTH ? error.substring(0, MAX_ERROR_LENGTH) : error;
        jdbc.update("update outbox_message set attempts = attempts + 1, last_error = ? where id = ?", truncated, id);
    }
}
