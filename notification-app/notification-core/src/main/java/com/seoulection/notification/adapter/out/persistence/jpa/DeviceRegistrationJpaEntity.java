package com.seoulection.notification.adapter.out.persistence.jpa;

import com.seoulection.configuration.persistence.BaseEntity;
import com.seoulection.notification.domain.model.DevicePlatform;
import com.seoulection.notification.domain.model.DeviceRegistration;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "device_registration")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DeviceRegistrationJpaEntity extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "device_token", nullable = false, length = 512)
    private String deviceToken;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private DevicePlatform platform;

    /** 더 이상 유효하지 않다고 확인된 시각. 지우지 않고 남긴다. */
    @Column(name = "revoked_at")
    private Instant revokedAt;

    DeviceRegistrationJpaEntity(Long userId, String deviceToken, DevicePlatform platform) {
        this.userId = userId;
        this.deviceToken = deviceToken;
        this.platform = platform;
    }

    DeviceRegistration toDomain() {
        return new DeviceRegistration(id, userId, deviceToken, platform, revokedAt);
    }

    /** 같은 토큰이 다시 등록되면 소유자와 플랫폼을 갱신하고 되살린다(앱 재설치). */
    void reactivate(Long userId, DevicePlatform platform) {
        this.userId = userId;
        this.platform = platform;
        this.revokedAt = null;
    }

    void revoke(Instant at) {
        this.revokedAt = at;
    }

    boolean isOwnedBy(Long otherUserId) {
        return userId.equals(otherUserId);
    }

    boolean isActive() {
        return revokedAt == null;
    }
}
