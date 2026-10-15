package com.seoulection.identity.outbox.application.port.out;

/** 메시지 한 건을 브로커에 보낸다. <b>브로커가 받았다고 확인할 때까지 기다린다</b> — 실패하면 예외. */
public interface MessagePublisher {

    void publish(String topic, String key, String payload);
}
