package com.seoulection.notification.presentation.dto;

import com.seoulection.notification.domain.entity.Notification;
import com.seoulection.notification.domain.entity.NotificationType;

import java.time.Instant;

/** ⚠️ {@code eventKey} 는 내보내지 않는다 — 내부 중복 방지용이라 클라이언트가 알 필요가 없다. */
public record NotificationResponse(
        Long id,
        NotificationType type,
        String title,
        String body,
        Instant createdAt,
        boolean read
) {
    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(n.id(), n.type(), n.title(), n.body(), n.createdAt(), n.isRead());
    }
}
