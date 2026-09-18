package com.seoulection.notification.adapter.out.persistence.jpa;

import com.seoulection.configuration.persistence.BaseEntity;
import com.seoulection.notification.domain.model.Notification;
import com.seoulection.notification.domain.model.NotificationTargetType;
import com.seoulection.notification.domain.model.NotificationType;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * ⚠️ 여기서는 {@code BaseEntity} 를 상속해도 안전하다. 알림은 <b>새로 만들어 저장</b>하거나
 * <b>불러와서 수정</b>할 뿐, 도메인 객체로부터 detached 엔티티를 재구성해 저장하지 않는다.
 * (사용자 엔티티가 상속하지 않는 이유는 {@code BaseEntity} javadoc 참조.)
 */
@Entity
@Table(name = "notification")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationJpaEntity extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private NotificationType type;

    @Column(name = "event_key", nullable = false)
    private String eventKey;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false, length = 1024)
    private String body;

    /** 눌렀을 때 갈 곳. 목록형이면 targetId 는 null 이다. */
    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", length = 32)
    private NotificationTargetType targetType;

    /** 문자열이다(V2) — 상품 식별자가 varchar 다. */
    @Column(name = "target_id", length = 64)
    private String targetId;

    /** 읽은 시각. null = 안 읽음. boolean 이 아닌 이유는 도메인 record 주석 참조. */
    @Column(name = "read_at")
    private Instant readAt;

    Notification toDomain() {
        return new Notification(id, userId, type, eventKey, title, body, targetType, targetId, getCreatedAt(), readAt);
    }

    void markRead(Instant at) {
        if (this.readAt == null) {   // 이미 읽은 알림의 시각을 덮어쓰지 않는다
            this.readAt = at;
        }
    }
}
