package com.seoulection.notification.infrastructure.push;

import com.seoulection.notification.application.port.PushSender;
import com.seoulection.notification.domain.entity.DeviceRegistration;
import com.seoulection.notification.domain.entity.Notification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 실제로 보내지 않고 <b>로그만 남기는</b> 발송기.
 *
 * <p>🔴 <b>기본 구현이다.</b> 실제 제공자(FCM 등)는 자격증명과 앱 등록이 선행되어야 하고
 * (명세 D-05), SDK 가 Jackson 2 를 끌고 온다(research.md R9). 그것들이 준비되기 전까지
 * 알림 <b>생성·중복방지·읽음 처리</b>는 이 구현으로 전부 검증할 수 있다.
 *
 * <p>⚠️ 운영에 이 구현이 뜬 채로 두면 <b>알림이 아무에게도 안 간다.</b> 그런데 앱의 알림 목록에는
 * 보이므로 "되는 것처럼" 보인다. 제공자를 붙일 때 이 빈이 비활성인지 반드시 확인할 것.
 */
@Component
@ConditionalOnProperty(name = "app.notification.push-provider", havingValue = "logging", matchIfMissing = true)
public class LoggingPushSender implements PushSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingPushSender.class);

    @Override
    public Result send(DeviceRegistration device, Notification notification) {
        log.info("[푸시 미발송 — logging 구현] userId={}, platform={}, title={}",
                device.userId(), device.platform(), notification.title());
        return Result.DELIVERED;
    }
}
