package com.seoulection.userdeletion.adapter.in.kafka;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 처리할 수 없는 메시지는 예외 — 리스너가 건너뛰지 않고 재시도하게(파티션이 멈춰 눈에 띈다). */
class UserDeletedMessageTest {

    @Test
    @DisplayName("계약(v1) 메시지는 통과한다")
    void acceptsV1() {
        UserDeletedMessage message = new UserDeletedMessage(UUID.randomUUID(), "USER_DELETED", 1, Instant.now(), 5L);
        assertThat(message.requireSupported().userId()).isEqualTo(5L);
    }

    @Test
    @DisplayName("다른 이벤트·다른 버전·userId 누락은 거부한다")
    void rejectsUnsupported() {
        assertThatThrownBy(() -> new UserDeletedMessage(UUID.randomUUID(), "USER_WITHDRAWN", 1, Instant.now(), 5L).requireSupported())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new UserDeletedMessage(UUID.randomUUID(), "USER_DELETED", 2, Instant.now(), 5L).requireSupported())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new UserDeletedMessage(UUID.randomUUID(), "USER_DELETED", null, Instant.now(), 5L).requireSupported())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new UserDeletedMessage(UUID.randomUUID(), "USER_DELETED", 1, Instant.now(), null).requireSupported())
                .isInstanceOf(IllegalArgumentException.class);
    }
}
