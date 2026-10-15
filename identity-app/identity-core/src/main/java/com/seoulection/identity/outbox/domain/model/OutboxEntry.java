package com.seoulection.identity.outbox.domain.model;

import java.time.Instant;
import java.util.UUID;

/** outbox 에 새로 쌓을 메시지 한 건. {@code payload} 는 이미 직렬화된 JSON 이다 — 릴레이는 그대로 보낸다. */
public record OutboxEntry(UUID eventId, String eventType, String topic, String messageKey, String payload,
                          Instant occurredAt) {
}
