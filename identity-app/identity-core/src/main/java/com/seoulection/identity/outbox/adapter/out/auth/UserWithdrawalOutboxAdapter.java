package com.seoulection.identity.outbox.adapter.out.auth;

import com.seoulection.identity.auth.application.port.out.UserWithdrawalEvents;
import com.seoulection.identity.outbox.application.port.out.OutboxRepository;
import com.seoulection.identity.outbox.domain.model.OutboxEntry;
import com.seoulection.identity.outbox.domain.model.UserWithdrawnEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;

/**
 * identity-auth 가 정의한 {@link UserWithdrawalEvents} 의 구현 — 탈퇴 이벤트를 <b>outbox 에 쌓기만</b> 한다.
 *
 * <p>호출자({@code AccountService.withdraw})의 트랜잭션 안에서 돈다. 발행은 {@code OutboxRelayService} 가 커밋 뒤에 한다.
 * <p>key 는 userId 문자열 — 한 사용자의 이벤트가 같은 파티션에 들어가 순서가 지켜진다.
 */
@Component
public class UserWithdrawalOutboxAdapter implements UserWithdrawalEvents {

    private final OutboxRepository outbox;
    private final ObjectMapper objectMapper;
    private final String topic;

    public UserWithdrawalOutboxAdapter(OutboxRepository outbox, ObjectMapper objectMapper,
                                       @Value("${identity.events.user-withdrawn-topic}") String topic) {
        this.outbox = outbox;
        this.objectMapper = objectMapper;
        this.topic = topic;
    }

    @Override
    public void recordWithdrawn(Long userId, Instant withdrawnAt) {
        UserWithdrawnEvent event = UserWithdrawnEvent.of(userId, withdrawnAt);
        outbox.append(new OutboxEntry(event.eventId(), UserWithdrawnEvent.EVENT_TYPE, topic,
                String.valueOf(userId), objectMapper.writeValueAsString(event), withdrawnAt));
    }
}
