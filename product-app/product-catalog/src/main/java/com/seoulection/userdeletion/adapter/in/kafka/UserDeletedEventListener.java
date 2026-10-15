package com.seoulection.userdeletion.adapter.in.kafka;

import com.seoulection.configuration.kafka.ContractEventListenerAutoConfiguration;
import com.seoulection.userdeletion.application.service.UserDataErasureService;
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

    private final UserDataErasureService userDataErasureService;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = "${product.events.user-deleted-topic}",
            containerFactory = ContractEventListenerAutoConfiguration.CONTRACT_EVENT_LISTENER_CONTAINER_FACTORY)
    public void onUserDeleted(String payload) {
        UserDeletedMessage message = objectMapper.readValue(payload, UserDeletedMessage.class).requireSupported();
        userDataErasureService.eraseUserData(message.userId());
    }
}
