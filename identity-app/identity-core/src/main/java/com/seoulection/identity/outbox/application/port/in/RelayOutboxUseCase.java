package com.seoulection.identity.outbox.application.port.in;

/** 쌓인 outbox 메시지를 브로커로 보낸다. */
public interface RelayOutboxUseCase {

    /** @return 이번에 발행에 성공한 건수 */
    int relayPending();
}
