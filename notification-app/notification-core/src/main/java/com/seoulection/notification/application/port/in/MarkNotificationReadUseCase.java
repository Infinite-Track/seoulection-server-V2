package com.seoulection.notification.application.port.in;

/**
 * 읽음 처리.
 *
 * <p>🔴 {@code userId} 를 함께 받는다 — 남의 알림 식별자를 넣어도 처리되면 안 된다.
 *
 * @return 없거나 남의 것이면 {@code false}
 */
public interface MarkNotificationReadUseCase {

    boolean markRead(Long userId, Long notificationId);
}
