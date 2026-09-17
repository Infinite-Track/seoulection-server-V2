package com.seoulection.notification.application.port.out;

import java.util.List;

/**
 * "이 알림을 받을 사람이 누구인가"를 <b>identity 에 물어보는</b> 포트.
 *
 * <p>🔴 <b>수신 동의는 이 서비스가 소유하지 않는다</b>(명세 A-15). identity 의 동의 도메인이 갖고,
 * 여기는 읽기만 한다. 복제하면 동의 기록이 두 곳에 생겨 어느 쪽이 진실인지 갈린다.
 *
 * <p>⚠️ <b>발송 직전에</b> 부를 것. 사건이 생긴 시점에만 확인하면 그 사이에 철회한 사용자에게 발송된다.
 */
public interface NotificationAudience {

    /**
     * 알림 수신에 동의한 사용자 식별자.
     *
     * <p>⚠️ identity 가 응답하지 않으면 예외를 던진다. <b>빈 목록으로 뭉개지 말 것</b> —
     * "아무도 동의 안 함"과 "물어보지 못함"은 다르고, 뭉개면 장애가 조용한 미발송이 된다.
     */
    List<Long> notifiableUserIds();
}
