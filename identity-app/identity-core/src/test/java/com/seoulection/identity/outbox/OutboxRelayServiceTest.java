package com.seoulection.identity.outbox;

import com.seoulection.identity.outbox.application.port.out.MessagePublisher;
import com.seoulection.identity.outbox.application.port.out.OutboxRepository;
import com.seoulection.identity.outbox.application.service.OutboxRelayService;
import com.seoulection.identity.outbox.domain.model.OutboxEntry;
import com.seoulection.identity.outbox.domain.model.PendingMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** 릴레이의 실패 정책 — 브로커가 거절하면 기록을 남기고 그 회차를 멈춘다. 저장소·발행기는 메모리 가짜다. */
class OutboxRelayServiceTest {

    private final FakeOutbox outbox = new FakeOutbox();
    private final FakePublisher publisher = new FakePublisher();
    private final OutboxRelayService relay = new OutboxRelayService(outbox, publisher, 50);

    @Test
    @DisplayName("보낸 메시지는 발행 처리되고 다음 회차에 다시 보내지 않는다")
    void publishesAndMarks() {
        outbox.add(1, "k1");
        outbox.add(2, "k2");

        assertThat(relay.relayPending()).isEqualTo(2);
        assertThat(publisher.sentKeys).containsExactly("k1", "k2");
        assertThat(outbox.published).containsOnlyKeys(1L, 2L);

        assertThat(relay.relayPending()).isZero();
        assertThat(publisher.sentKeys).hasSize(2);
    }

    @Test
    @DisplayName("★ 브로커가 실패하면 그 행은 미발행으로 남고(실패 기록) 뒤의 행은 이번 회차에 건드리지 않는다")
    void stopsBatchOnFailure() {
        outbox.add(1, "k1");
        outbox.add(2, "k2");
        outbox.add(3, "k3");
        publisher.failOn = "k2";

        assertThat(relay.relayPending()).isEqualTo(1);
        assertThat(outbox.published).containsOnlyKeys(1L);
        assertThat(outbox.failures).containsOnlyKeys(2L);
        assertThat(publisher.sentKeys).containsExactly("k1");

        // 브로커가 돌아오면 남은 것이 순서대로 나간다 — 유실 없음.
        publisher.failOn = null;
        assertThat(relay.relayPending()).isEqualTo(2);
        assertThat(publisher.sentKeys).containsExactly("k1", "k2", "k3");
    }

    private static final class FakeOutbox implements OutboxRepository {
        final List<PendingMessage> rows = new ArrayList<>();
        final Map<Long, Instant> published = new HashMap<>();
        final Map<Long, String> failures = new HashMap<>();

        void add(long id, String key) {
            rows.add(new PendingMessage(id, "identity.user.deleted.v1", key, "{}"));
        }

        @Override
        public void append(OutboxEntry entry) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<PendingMessage> lockPending(int limit) {
            return rows.stream().filter(r -> !published.containsKey(r.id())).limit(limit).toList();
        }

        @Override
        public void markPublished(long id, Instant publishedAt) {
            published.put(id, publishedAt);
        }

        @Override
        public void markFailed(long id, String error) {
            failures.put(id, error);
        }
    }

    private static final class FakePublisher implements MessagePublisher {
        final List<String> sentKeys = new ArrayList<>();
        String failOn;

        @Override
        public void publish(String topic, String key, String payload) {
            if (key.equals(failOn)) {
                throw new IllegalStateException("broker down");
            }
            sentKeys.add(key);
        }
    }
}
