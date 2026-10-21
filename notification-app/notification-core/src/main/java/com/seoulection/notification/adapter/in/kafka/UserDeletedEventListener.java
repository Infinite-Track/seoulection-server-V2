package com.seoulection.notification.adapter.in.kafka;

import com.seoulection.configuration.kafka.ContractEventListenerAutoConfiguration;
import com.seoulection.notification.application.port.in.EraseUserDataUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * 회원 탈퇴 이벤트의 입구. 본문을 문자열로 받아 직접 해석한다 — 발행자가 타입 헤더 없는 순수 JSON 을 보내기 때문이다
 * (계약 팩토리 {@link ContractEventListenerAutoConfiguration}).
 *
 * <p>실패(해석 실패·DB 장애)는 예외로 올린다 — 계약 팩토리가 <b>건너뛰지 않고</b> 간격을 늘려 가며 재시도한다.
 * 여기서 예외를 삼키면 그 탈퇴는 영영 처리되지 않는다.
 */
@Component
@RequiredArgsConstructor
public class UserDeletedEventListener {

    private final EraseUserDataUseCase eraseUserData;
    private final ObjectMapper objectMapper;

    /**
     * 그룹은 계약(asyncapi.yaml)의 {@code x-consumer-group} 을 따른다 — 서비스 기본 그룹({@code spring.kafka.consumer.group-id})을 덮는다.
     * ⚠️ 바꾸면 커밋된 오프셋이 없는 새 그룹이라 보관 중인 처음부터 다시 읽는다(삭제가 멱등이라 무해하다).
     */
    @KafkaListener(topics = "${notification.events.user-deleted-topic}",
            groupId = "${notification.events.user-deleted-group}",
            containerFactory = ContractEventListenerAutoConfiguration.CONTRACT_EVENT_LISTENER_CONTAINER_FACTORY)
    public void onUserDeleted(String payload) {
        UserDeletedMessage message = objectMapper.readValue(payload, UserDeletedMessage.class).requireSupported();
        eraseUserData.eraseUserData(message.userId());
    }
}
