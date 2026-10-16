package com.seoulection.notification.adapter.out.persistence.jpa;

import com.seoulection.notification.domain.model.Notification;
import com.seoulection.notification.application.port.out.NotificationRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class NotificationRepositoryImpl implements NotificationRepository {

    private final NotificationJpaRepository jpaRepository;
    private final EntityManager entityManager;

    /**
     * 한 트랜잭션 안에서 사용자 수만큼 삽입한다.
     *
     * <p>충돌하면 {@code RETURNING} 이 <b>아무 행도 주지 않는다</b> — 그게 곧 "이미 있다"는 신호다.
     * 예외가 아니므로 트랜잭션이 abort 되지 않고, 중복이 섞여 있어도 나머지가 정상 커밋된다.
     */
    @Override
    @Transactional
    public List<Notification> saveAllIfNew(List<Notification> notifications) {
        List<Long> insertedIds = new ArrayList<>();
        for (Notification n : notifications) {
            @SuppressWarnings("unchecked")
            List<Long> returned = entityManager.createNativeQuery("""
                            insert into notification
                                (user_id, type, event_key, title, body, target_type, target_id, created_at, updated_at)
                            values (:userId, :type, :eventKey, :title, :body, :targetType, :targetId, now(), now())
                            on conflict (user_id, event_key) do nothing
                            returning id
                            """, Long.class)
                    .setParameter("userId", n.userId())
                    .setParameter("type", n.type().name())
                    .setParameter("eventKey", n.eventKey())
                    .setParameter("title", n.title())
                    .setParameter("body", n.body())
                    .setParameter("targetType", n.targetType() == null ? null : n.targetType().name())
                    .setParameter("targetId", n.targetId())
                    .getResultList();
            insertedIds.addAll(returned);
        }
        if (insertedIds.isEmpty()) {
            return List.of();
        }
        return jpaRepository.findAllById(insertedIds).stream()
                .map(NotificationJpaEntity::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Notification> findByUser(Long userId, int limit) {
        return jpaRepository.findByUserIdOrderByIdDesc(Limit.of(limit), userId).stream()
                .map(NotificationJpaEntity::toDomain)
                .toList();
    }

    /** ⚠️ userId 를 조건에 넣는다 — 남의 알림을 읽음 처리할 수 없어야 한다. */
    @Override
    @Transactional
    public boolean markRead(Long id, Long userId) {
        return jpaRepository.findByIdAndUserId(id, userId)
                .map(entity -> {
                    entity.markRead(Instant.now());
                    return true;
                })
                .orElse(false);
    }

    @Override
    public int deleteAllOf(Long userId) {
        return jpaRepository.deleteAllByUserId(userId);
    }
}
