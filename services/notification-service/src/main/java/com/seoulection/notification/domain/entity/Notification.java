package com.seoulection.notification.domain.entity;

import java.time.Instant;

/**
 * 사용자에게 전달할 <b>하나의 알림</b>.
 *
 * @param eventKey   이 알림을 만든 <b>원 사건의 식별자</b>.
 *                   🔴 중복 방지의 유일한 근거다(FR-022c). 같은 사건이 두 번 들어와도
 *                   {@code (userId, eventKey)} 유일 제약이 두 번째를 막는다.
 *                   ⚠️ <b>발행하는 쪽이 만든다.</b> 알림 서비스가 생성하면 재발행을 구분할 근거가 사라진다.
 * @param targetType 눌렀을 때 갈 곳. 없으면 사용자가 알림을 봐도 아무 데도 못 간다.
 * @param targetId   {@code targetType} 이 특정 대상을 가리킬 때의 식별자. 목록형이면 null.
 *                   <b>문자열</b>이다 — 상품 식별자({@code products_catalog.id})가 varchar 라서다.
 * @param readAt     읽은 시각. null = 안 읽음.
 *                   ⚠️ boolean 이 아니라 시각이다 — "언제 읽었나"를 나중에 물을 수 있고,
 *                   이 저장소의 기존 관례와도 같다(likely-mistakes #18).
 */
public record Notification(
        Long id,
        Long userId,
        NotificationType type,
        String eventKey,
        String title,
        String body,
        NotificationTargetType targetType,
        String targetId,
        Instant createdAt,
        Instant readAt
) {
    public static Notification pending(Long userId, NotificationType type, String eventKey,
                                       String title, String body,
                                       NotificationTargetType targetType, String targetId) {
        return new Notification(null, userId, type, eventKey, title, body, targetType, targetId, null, null);
    }

    /** 같은 내용을 다른 사용자에게. 사건이 하나라 문구·이동대상이 동일하다. */
    public Notification forUser(Long otherUserId) {
        return new Notification(null, otherUserId, type, eventKey, title, body, targetType, targetId, null, null);
    }

    public boolean isRead() {
        return readAt != null;
    }
}
