package com.seoulection.notification.presentation.dto;

import com.seoulection.notification.domain.entity.Notification;
import com.seoulection.notification.domain.entity.NotificationTargetType;
import com.seoulection.notification.domain.entity.NotificationType;

import java.time.Instant;

/**
 * ⚠️ {@code eventKey} 는 내보내지 않는다 — 내부 중복 방지용이라 클라이언트가 알 필요가 없다.
 *
 * @param targetType 눌렀을 때 갈 곳. 없으면 알림을 봐도 아무 데도 못 간다.
 * @param targetId   {@code PRODUCT_DETAIL} 이면 상품 식별자, 목록형이면 null.
 *                   🔴 <b>문자열</b>이다 — 상품 식별자가 varchar 다. 클라이언트는 숫자로 파싱하지 말 것.
 */
public record NotificationResponse(
        Long id,
        NotificationType type,
        String title,
        String body,
        NotificationTargetType targetType,
        String targetId,
        Instant createdAt,
        boolean read
) {
    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(n.id(), n.type(), n.title(), n.body(),
                n.targetType(), n.targetId(), n.createdAt(), n.isRead());
    }
}
