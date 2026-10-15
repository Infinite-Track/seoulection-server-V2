package com.seoulection.productevent.adapter.out.persistence.jpa;

import com.seoulection.productevent.domain.ProductEventSource;
import com.seoulection.productevent.domain.ProductEventType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "product_event")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductEventJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // nullable — 탈퇴한 회원의 기록은 user_id 가 NULL 이다(V13, ProductEventRepository.detachUser).
    // 새 기록은 서비스가 늘 userId 를 채운다.
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "product_id", nullable = false, length = 64)
    private String productId;

    @Column(name = "recommendation_item_id")
    private Long recommendationItemId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 40)
    private ProductEventType eventType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ProductEventSource source;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public ProductEventJpaEntity(
            Long userId,
            String productId,
            Long recommendationItemId,
            ProductEventType eventType,
            ProductEventSource source,
            Instant createdAt
    ) {
        this.userId = userId;
        this.productId = productId;
        this.recommendationItemId = recommendationItemId;
        this.eventType = eventType;
        this.source = source;
        this.createdAt = createdAt;
    }
}
