package com.seoulection.notification.application.service;

import com.seoulection.notification.application.port.in.EraseUserDataUseCase;
import com.seoulection.notification.application.port.out.DeviceRegistrationRepository;
import com.seoulection.notification.application.port.out.NotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 회원 탈퇴(identity 의 {@code identity.user.deleted.v1})를 받아 기기 등록과 알림을 지운다.
 *
 * <p>기기를 먼저 지운다 — 이후 새 상품 알림 발송이 이 사용자의 단말로 나가지 않게. 한 트랜잭션이라 둘 중 하나만
 * 지워진 채 남지 않는다(실패하면 리스너가 같은 메시지를 다시 처리한다).
 *
 * <p>⚠️ 탈퇴 직전에 시작된 발송 회차는 이미 읽은 기기로 한 번 더 보낼 수 있다 — 이벤트는 비동기라 막을 수 없다.
 * 이후 회차부터는 identity 의 수신 대상 조회에서도 빠진다(탈퇴 사용자는 조회되지 않는다).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserDataErasureService implements EraseUserDataUseCase {

    private final DeviceRegistrationRepository devices;
    private final NotificationRepository notifications;

    @Override
    @Transactional
    public void eraseUserData(long userId) {
        int deviceCount = devices.deleteAllOf(userId);
        int notificationCount = notifications.deleteAllOf(userId);
        log.info("탈퇴 회원 데이터 정리: userId={} 기기 삭제={} 알림 삭제={}", userId, deviceCount, notificationCount);
    }
}
