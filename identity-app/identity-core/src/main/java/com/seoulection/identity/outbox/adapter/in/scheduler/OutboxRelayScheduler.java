package com.seoulection.identity.outbox.adapter.in.scheduler;

import com.seoulection.identity.outbox.application.port.in.RelayOutboxUseCase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * outbox 릴레이를 주기적으로 돌린다. 이전 회차가 끝난 뒤부터 잰다(fixedDelay) — 회차가 겹치지 않는다.
 *
 * <p>⚠️ 끄는 스위치를 {@code @ConditionalOnProperty} 로 두지 않았다 — 값을 잘못 적으면(예: {@code tru})
 * 빈이 조용히 안 만들어져 <b>탈퇴 이벤트가 영영 안 나간다</b>(likely-mistakes #38). boolean 으로 받으면
 * 잘못된 값은 기동 실패로 드러난다. 끄는 것은 테스트용이다(테스트가 릴레이를 직접 부른다).
 */
@Component
public class OutboxRelayScheduler {

    private final RelayOutboxUseCase relay;
    private final boolean enabled;

    public OutboxRelayScheduler(RelayOutboxUseCase relay,
                                @Value("${identity.outbox.relay.enabled:true}") boolean enabled) {
        this.relay = relay;
        this.enabled = enabled;
    }

    @Scheduled(fixedDelayString = "${identity.outbox.relay.interval:1s}")
    public void relay() {
        if (enabled) {
            relay.relayPending();
        }
    }
}
