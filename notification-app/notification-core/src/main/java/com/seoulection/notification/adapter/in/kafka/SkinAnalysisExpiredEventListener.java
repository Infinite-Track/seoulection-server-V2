package com.seoulection.notification.adapter.in.kafka;

import com.seoulection.configuration.kafka.ContractEventListenerAutoConfiguration;
import com.seoulection.notification.application.port.in.NotifySkinAnalysisReminderUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * 피부분석 만료 이벤트의 입구. 본문을 문자열로 받아 직접 해석한다 — 계약 팩토리
 * ({@link ContractEventListenerAutoConfiguration})는 타입 헤더를 보지 않는다. skin 은 타입 헤더를 붙여 보내지만
 * 그 값은 skin 의 클래스 경로라 여기서 쓸 수 없다.
 *
 * <p>실패(해석 실패·identity·DB 장애)는 예외로 올린다 — 계약 팩토리가 <b>건너뛰지 않고</b> 간격을 늘려 가며 재시도한다.
 */
@Component
@RequiredArgsConstructor
public class SkinAnalysisExpiredEventListener {

    private final NotifySkinAnalysisReminderUseCase notifySkinAnalysisReminder;
    private final ObjectMapper objectMapper;

    /**
     * 그룹은 계약(asyncapi.yaml {@code notificationConsumesAnalysisExpired})의 {@code x-consumer-group} 을 따른다 —
     * 서비스 기본 그룹({@code spring.kafka.consumer.group-id})을 덮는다.
     * ⚠️ 바꾸면 커밋된 오프셋이 없는 새 그룹이라 보관 중인 처음부터 다시 읽는다(중복은 eventKey 가 막는다).
     */
    @KafkaListener(topics = "${notification.events.skin-analysis-expired-topic}",
            groupId = "${notification.events.skin-analysis-expired-group}",
            containerFactory = ContractEventListenerAutoConfiguration.CONTRACT_EVENT_LISTENER_CONTAINER_FACTORY)
    public void onSkinAnalysisExpired(String payload) {
        SkinAnalysisExpiredMessage message =
                objectMapper.readValue(payload, SkinAnalysisExpiredMessage.class).requireSupported();
        notifySkinAnalysisReminder.notifyReminder(
                message.userId(), message.lastReportId(), message.reminderSequence(), message.thresholdDays());
    }
}
