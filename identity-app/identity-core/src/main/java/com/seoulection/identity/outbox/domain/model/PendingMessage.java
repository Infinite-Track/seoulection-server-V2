package com.seoulection.identity.outbox.domain.model;

/** 아직 발행되지 않은 outbox 메시지 — 릴레이가 보낼 대상. */
public record PendingMessage(long id, String topic, String messageKey, String payload) {
}
