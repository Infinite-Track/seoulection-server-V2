package com.seoulection.notification.application.service;

import com.seoulection.notification.application.port.in.NotifySkinAnalysisReminderUseCase;
import com.seoulection.notification.application.port.out.DeviceRegistrationRepository;
import com.seoulection.notification.application.port.out.NotificationAudience;
import com.seoulection.notification.application.port.out.NotificationRepository;
import com.seoulection.notification.application.port.out.PushSender;
import com.seoulection.notification.domain.model.DeviceRegistration;
import com.seoulection.notification.domain.model.Notification;
import com.seoulection.notification.domain.model.NotificationTargetType;
import com.seoulection.notification.domain.model.NotificationType;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 마지막 피부분석이 오래된 사용자에게 "다시 분석할 수 있다"고 알린다. skin 의 만료 이벤트 한 건 = 사용자 한 명.
 *
 * <p><b>흐름:</b> 순번 상한 확인 → 수신 동의 확인 → 알림 1건 생성(중복이면 끝) → 발송.
 *
 * <p>🔴 <b>예외는 identity 조회·DB 실패에서만 올라간다.</b> 호출자(Kafka 리스너)의 계약 팩토리가 그 메시지를 건너뛰지 않고
 * 재시도하므로 일시 장애는 결국 처리된다. 발송 실패는 예외가 아니다 — {@link PushSender} 가 값으로 돌려준다.
 */
@Service
@RequiredArgsConstructor
public class SkinAnalysisReminderNotifier implements NotifySkinAnalysisReminderUseCase {

    private static final Logger log = LoggerFactory.getLogger(SkinAnalysisReminderNotifier.class);

    /**
     * 한 리포트에 대해 보낼 최대 재알림 수(제품 결정 2026-10-21).
     * ⚠️ skin 은 사용자가 다시 분석할 때까지 재알림 간격({@code SKIN_EXPIRATION_REMINDER_INTERVAL})마다 순번을 올려
     * <b>끝없이</b> 발행한다. 상한은 여기서만 지킨다 — 넘는 순번은 받기만 하고 버린다.
     */
    static final int MAX_REMINDERS = 2;

    private final NotificationAudience audience;
    private final PushSender pushSender;
    private final NotificationRepository notifications;
    private final DeviceRegistrationRepository devices;

    @Override
    public void notifyReminder(long userId, String lastReportId, int reminderSequence, int thresholdDays) {
        if (reminderSequence > MAX_REMINDERS) {
            log.debug("피부분석 재알림 상한 초과 — 보내지 않는다. userId={} reportId={} sequence={}",
                    userId, lastReportId, reminderSequence);
            return;
        }

        // ⚠️ 발송 직전에 묻는다(NotificationAudience). 실패는 예외로 올린다 — "동의 안 함"으로 뭉개면 장애가 조용한 미발송이 된다.
        // 동의자 전체 목록을 받아 거른다 — identity 에 한 사람만 묻는 내부 API 가 아직 없다. 하루 한 번 배치(최대 batch-size 건)라 감당한다.
        if (!audience.notifiableUserIds().contains(userId)) {
            log.debug("피부분석 재알림 — 수신 미동의라 보내지 않는다. userId={}", userId);
            return;
        }

        // 🔴 사건 식별자는 eventId 가 아니라 (리포트, 순번)이다. skin 은 발행 뒤 DB 커밋이 실패하면 다음 스캔에서
        //    같은 순번을 새 eventId 로 다시 낸다 — eventId 로 잡으면 같은 재알림이 두 번 간다.
        String eventKey = "skin-analysis-reminder:%s:%d".formatted(lastReportId, reminderSequence);
        Notification notification = Notification.pending(
                userId, NotificationType.SKIN_ANALYSIS_REMINDER, eventKey,
                titleFor(reminderSequence), bodyFor(thresholdDays),
                NotificationTargetType.SKIN_ANALYSIS, null);

        // 🔴 생성과 발송을 나눈다 — 이미 있던 알림(재전달)은 빈 목록으로 돌아와 다시 보내지 않는다.
        List<Notification> created = notifications.saveAllIfNew(List.of(notification));
        if (created.isEmpty()) {
            log.debug("피부분석 재알림 중복 — 이미 만든 알림이다. eventKey={} userId={}", eventKey, userId);
            return;
        }

        // ── 발송. 트랜잭션 밖이다(NewProductNotifier 와 같은 이유).
        for (DeviceRegistration device : devices.activeOf(userId)) {
            PushSender.Result result = pushSender.send(device, created.getFirst());
            if (result == PushSender.Result.TOKEN_INVALID) {
                devices.revoke(device.id());
            }
        }
        log.info("피부분석 재알림 생성: userId={} reportId={} sequence={}", userId, lastReportId, reminderSequence);
    }

    /** 문구는 영어로 보낸다(제품 결정 2026-10-21). 저장된 알림 목록에도 이 문구 그대로 남는다. */
    private String titleFor(int reminderSequence) {
        return reminderSequence == 1 ? "Your skin analysis is ready again" : "Time to check in on your skin?";
    }

    private String bodyFor(int thresholdDays) {
        return "It's been %d days since your last analysis. See how your skin is doing now.".formatted(thresholdDays);
    }
}
