package com.seoulection.notification.application.port.out;

import com.seoulection.notification.domain.model.DeviceRegistration;
import com.seoulection.notification.domain.model.Notification;

/**
 * 외부 푸시 제공자로 실제 발송하는 포트(Constitution 원칙 V).
 *
 * <p>제공자를 바꿔도 알림 도메인은 바뀌지 않아야 한다. 그래서 구현만 교체한다.
 */
public interface PushSender {

    /**
     * 한 기기로 보낸다.
     *
     * @return 발송 결과. 🔴 <b>예외를 던지지 않는다</b> — 한 기기의 실패가 같은 사용자의 다른 기기나
     *         다른 사용자의 발송을 막으면 안 된다(FR-022b). 실패는 값으로 돌려주고 호출자가 판단한다.
     */
    Result send(DeviceRegistration device, Notification notification);

    enum Result {
        /** 제공자가 받아들였다. */
        DELIVERED,
        /** 🔴 기기 토큰이 더 이상 유효하지 않다 — 그 등록을 정리해야 한다(앱 삭제 등). */
        TOKEN_INVALID,
        /** 일시적 실패(제공자 장애·한도). 등록은 살려둔다. */
        TEMPORARY_FAILURE
    }
}
