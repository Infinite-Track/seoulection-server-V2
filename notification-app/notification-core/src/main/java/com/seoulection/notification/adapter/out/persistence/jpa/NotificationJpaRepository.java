package com.seoulection.notification.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/** infra 내부용. 도메인·application 은 포트만 본다(spring.md). */
interface NotificationJpaRepository extends JpaRepository<NotificationJpaEntity, Long> {

    List<NotificationJpaEntity> findByUserIdOrderByIdDesc(org.springframework.data.domain.Limit limit, Long userId);

    Optional<NotificationJpaEntity> findByIdAndUserId(Long id, Long userId);

    @Modifying
    @Query("delete from NotificationJpaEntity notification where notification.userId = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);
}
