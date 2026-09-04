package com.seoulection.notification.infrastructure.persistence.jpa;

import com.seoulection.notification.domain.entity.DeviceRegistration;
import com.seoulection.notification.domain.repository.DeviceRegistrationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Repository
@RequiredArgsConstructor
public class DeviceRegistrationRepositoryImpl implements DeviceRegistrationRepository {

    private final DeviceRegistrationJpaRepository jpaRepository;

    /**
     * ⚠️ 같은 기기 토큰이 다시 오면 <b>새 행을 만들지 않고 되살린다.</b> 앱을 지웠다 다시 깔면
     * 같은 토큰이 올 수 있는데, 새로 넣으면 유일 제약에 걸려 등록이 실패한다.
     */
    @Override
    @Transactional
    public DeviceRegistration register(Long userId, DeviceRegistration registration) {
        return jpaRepository.findByDeviceToken(registration.deviceToken())
                .map(existing -> {
                    existing.reactivate(userId, registration.platform());
                    return existing;
                })
                .orElseGet(() -> jpaRepository.save(new DeviceRegistrationJpaEntity(
                        userId, registration.deviceToken(), registration.platform())))
                .toDomain();
    }

    @Override
    @Transactional(readOnly = true)
    public List<DeviceRegistration> activeOf(Long userId) {
        return jpaRepository.findByUserIdAndRevokedAtIsNull(userId).stream()
                .map(DeviceRegistrationJpaEntity::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, List<DeviceRegistration>> activeOf(Collection<Long> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        return jpaRepository.findByUserIdInAndRevokedAtIsNull(userIds).stream()
                .map(DeviceRegistrationJpaEntity::toDomain)
                .collect(Collectors.groupingBy(DeviceRegistration::userId));
    }

    @Override
    @Transactional
    public void revoke(Long registrationId) {
        jpaRepository.findById(registrationId).ifPresent(entity -> entity.revoke(Instant.now()));
    }
}
