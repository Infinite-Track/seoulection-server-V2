package com.seoulection.notification.application.port.in;

/**
 * 기기 해제(로그아웃·알림 끄기).
 *
 * <p>🔴 본인 소유·활성인 등록만 해제한다 — 없음·남의 것·이미 해제는 조용히 아무 일도 하지 않는다
 * (존재 여부를 알려주지 않는다, 멱등).
 */
public interface UnregisterDeviceUseCase {

    void unregisterDevice(Long userId, String deviceToken);
}
