package com.seoulection.userdeletion.adapter.in.kafka;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.UUID;

/**
 * {@code identity.user.deleted.v1} 의 본문 — seoulection-event-contracts {@code schemas/identity/user-deleted.v1.schema.json}.
 *
 * <p>모르는 필드는 무시한다 — 계약상 필드 추가는 같은 버전 안에서 일어날 수 있다(계약 README "버전 올리기").
 * 래퍼 타입인 이유: 필드가 빠진 메시지를 0 이 아니라 null 로 받아 {@link #requireSupported()} 에서 거르기 위해서다.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
record UserDeletedMessage(UUID eventId, String eventType, Integer schemaVersion, Instant occurredAt, Long userId) {

    static final String EVENT_TYPE = "USER_DELETED";
    static final int SCHEMA_VERSION = 1;

    /** 이 리스너가 처리할 수 있는 메시지인지 확인한다. 아니면 예외 — 건너뛰지 않고 재시도된다(파티션이 멈춘다). */
    UserDeletedMessage requireSupported() {
        if (!EVENT_TYPE.equals(eventType) || schemaVersion == null || schemaVersion != SCHEMA_VERSION) {
            throw new IllegalArgumentException(
                    "처리할 수 없는 회원 탈퇴 이벤트: eventType=" + eventType + " schemaVersion=" + schemaVersion + " eventId=" + eventId);
        }
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("회원 탈퇴 이벤트에 userId 가 없다: eventId=" + eventId);
        }
        return this;
    }
}
