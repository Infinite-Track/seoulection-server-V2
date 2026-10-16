package com.seoulection.notification.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

interface DeviceRegistrationJpaRepository extends JpaRepository<DeviceRegistrationJpaEntity, Long> {

    Optional<DeviceRegistrationJpaEntity> findByDeviceToken(String deviceToken);

    List<DeviceRegistrationJpaEntity> findByUserIdAndRevokedAtIsNull(Long userId);

    List<DeviceRegistrationJpaEntity> findByUserIdInAndRevokedAtIsNull(java.util.Collection<Long> userIds);

    @Modifying
    @Query("delete from DeviceRegistrationJpaEntity registration where registration.userId = :userId")
    int deleteAllByUserId(@Param("userId") Long userId);
}
