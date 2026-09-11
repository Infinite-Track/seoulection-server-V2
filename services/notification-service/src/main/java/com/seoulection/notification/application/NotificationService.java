package com.seoulection.notification.application;

import com.seoulection.notification.domain.entity.DevicePlatform;
import com.seoulection.notification.domain.entity.DeviceRegistration;
import com.seoulection.notification.domain.entity.Notification;
import com.seoulection.notification.domain.repository.DeviceRegistrationRepository;
import com.seoulection.notification.domain.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/** 사용자가 직접 부르는 것들 — 기기 등록, 알림 목록·읽음. */
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notifications;
    private final DeviceRegistrationRepository devices;

    public DeviceRegistration registerDevice(Long userId, String deviceToken, DevicePlatform platform) {
        return devices.register(userId, new DeviceRegistration(null, userId, deviceToken, platform, null));
    }

    /**
     * 기기 해제. 🔴 본인 소유·활성인 등록만 해제한다 — 없음·남의 것·이미 해제는 조용히 아무 일도 하지 않는다
     * (존재 여부를 알려주지 않는다, 멱등).
     */
    public void unregisterDevice(Long userId, String deviceToken) {
        devices.revokeOwned(userId, deviceToken);
    }

    public List<Notification> myNotifications(Long userId, int limit) {
        return notifications.findByUser(userId, limit);
    }

    /**
     * 읽음 처리.
     *
     * <p>🔴 {@code userId} 를 함께 넘긴다 — 남의 알림 식별자를 넣어도 처리되면 안 된다.
     * 없거나 남의 것이면 {@code false}.
     */
    public boolean markRead(Long userId, Long notificationId) {
        return notifications.markRead(notificationId, userId);
    }
}
