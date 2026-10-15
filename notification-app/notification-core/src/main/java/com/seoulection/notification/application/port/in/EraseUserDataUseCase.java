package com.seoulection.notification.application.port.in;

/**
 * 회원 탈퇴 — 이 서비스가 가진 그 사용자의 데이터(기기 등록·알림)를 지운다.
 *
 * <p>몇 번 불러도 결과가 같다(멱등). 탈퇴 이벤트는 최소 1회 오므로 같은 탈퇴가 두 번 올 수 있다.
 */
public interface EraseUserDataUseCase {

    void eraseUserData(long userId);
}
