package com.seoulection.notification.infrastructure.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

interface DeviceRegistrationJpaRepository extends JpaRepository<DeviceRegistrationJpaEntity, Long> {

    Optional<DeviceRegistrationJpaEntity> findByDeviceToken(String deviceToken);

    List<DeviceRegistrationJpaEntity> findByUserIdAndRevokedAtIsNull(Long userId);

    List<DeviceRegistrationJpaEntity> findByUserIdInAndRevokedAtIsNull(java.util.Collection<Long> userIds);
}
