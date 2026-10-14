package com.seoulection.identity.outbox.application.service;

import com.seoulection.identity.outbox.application.port.in.RelayOutboxUseCase;
import com.seoulection.identity.outbox.application.port.out.MessagePublisher;
import com.seoulection.identity.outbox.application.port.out.OutboxRepository;
import com.seoulection.identity.outbox.domain.model.PendingMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * outbox 릴레이 — 커밋된 메시지를 브로커로 옮긴다.
 *
 * <h2>보장: 최소 1회(at-least-once)</h2>
 * 브로커가 받은 뒤 {@code published_at} 기록 전에 죽으면 다음 회차에 <b>같은 메시지를 또 보낸다.</b>
 * 그래서 소비자는 {@code eventId} 로 거르거나 멱등하게 처리해야 한다(계약 저장소 topics.md).
 *
 * <h2>실패하면 그 회차를 멈춘다</h2>
 * 브로커 장애면 나머지도 어차피 실패한다 — 계속 두드리면 건마다 타임아웃을 기다리며 행 잠금만 길어진다.
 * 실패한 행은 {@code attempts}·{@code last_error} 만 남기고 미발행으로 둔다(다음 회차에 다시 시도).
 */
@Slf4j
@Service
public class OutboxRelayService implements RelayOutboxUseCase {

    private final OutboxRepository outbox;
    private final MessagePublisher publisher;
    private final int batchSize;

    public OutboxRelayService(OutboxRepository outbox, MessagePublisher publisher,
                              @Value("${identity.outbox.relay.batch-size:50}") int batchSize) {
        this.outbox = outbox;
        this.publisher = publisher;
        this.batchSize = batchSize;
    }

    @Override
    @Transactional
    public int relayPending() {
        List<PendingMessage> batch = outbox.lockPending(batchSize);
        int published = 0;
        for (PendingMessage message : batch) {
            try {
                publisher.publish(message.topic(), message.messageKey(), message.payload());
            } catch (RuntimeException e) {
                log.warn("outbox 발행 실패 — 다음 회차에 다시 시도: id={} topic={} key={}",
                        message.id(), message.topic(), message.messageKey(), e);
                outbox.markFailed(message.id(), String.valueOf(e.getMessage()));
                break;
            }
            outbox.markPublished(message.id(), Instant.now());
            published++;
        }
        return published;
    }
}
