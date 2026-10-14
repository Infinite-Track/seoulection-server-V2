package com.seoulection.identity.outbox.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * 회원 탈퇴 이벤트 v1 — {@code seoulection-event-contracts} 의 {@code schemas/identity/user-withdrawn.v1.schema.json} 과
 * <b>필드 이름·타입이 같아야 한다</b>(JSON 키 = 이 record 의 컴포넌트 이름). 테스트가 스키마 사본과 대조한다.
 *
 * <p>⚠️ 필드를 지우거나 이름·타입을 바꾸는 것은 깨지는 변경이다 — 계약 저장소에 v2 를 먼저 만들 것.
 */
public record UserWithdrawnEvent(UUID eventId, String eventType, int schemaVersion, Instant occurredAt, long userId) {

    public static final String EVENT_TYPE = "USER_WITHDRAWN";
    public static final int SCHEMA_VERSION = 1;

    public static UserWithdrawnEvent of(long userId, Instant withdrawnAt) {
        return new UserWithdrawnEvent(UUID.randomUUID(), EVENT_TYPE, SCHEMA_VERSION, withdrawnAt, userId);
    }
}
