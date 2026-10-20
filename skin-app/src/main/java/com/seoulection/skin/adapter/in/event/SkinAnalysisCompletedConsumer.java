package com.seoulection.skin.adapter.in.event;

import com.seoulection.contract.skin.AnalysisCompletedV1;
import com.seoulection.skin.application.service.SkinAnalysisCompletionService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * 모델 워커의 완료 이벤트 입구. 본문을 문자열로 받아 계약 DTO 로 직접 해석한다(타입 헤더 없는 순수 JSON).
 * 저장(모델 원문·리포트·요청 상태)은 {@link SkinAnalysisCompletionService} 가 하고,
 * 프론트는 상태 조회 API 를 폴링해 결과를 가져가므로 여기서 따로 알리지 않는다.
 */
@Component
@RequiredArgsConstructor
public class SkinAnalysisCompletedConsumer {

    private final ObjectMapper objectMapper;
    private final SkinAnalysisCompletionService completion;

    @KafkaListener(topics = AnalysisCompletedV1.TOPIC)
    public void consume(String payload) {
        AnalysisCompletedV1 event = objectMapper.readValue(payload, AnalysisCompletedV1.class);
        // 계약 0.7.0 — 이 이벤트는 봉투가 선택이다(모델 워커가 싣지 않는다). 실려 왔을 때만 맞는지 본다.
        // 중복은 eventId 가 아니라 requestId 로 거른다(완료 서비스가 이미 끝난 요청을 건너뛴다).
        if ((event.eventType() != null && !AnalysisCompletedV1.EVENT_TYPE.equals(event.eventType()))
                || (event.schemaVersion() != null && event.schemaVersion() != AnalysisCompletedV1.SCHEMA_VERSION)) {
            throw new IllegalArgumentException("Unsupported skin analysis completed contract");
        }
        completion.complete(event, payload);
    }
}
