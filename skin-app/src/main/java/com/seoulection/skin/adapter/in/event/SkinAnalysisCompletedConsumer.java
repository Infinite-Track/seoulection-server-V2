package com.seoulection.skin.adapter.in.event;

import com.seoulection.contract.skin.AnalysisCompletedV1;
import com.seoulection.skin.application.service.SkinAnalysisCompletionService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * 모델 워커의 완료 이벤트 입구. 본문을 문자열로 받아 계약 DTO 로 직접 해석한다(타입 헤더 없는 순수 JSON).
 * 저장(요청 상태 + 리포트의 모델 결과)은 {@link SkinAnalysisCompletionService} 가 한 트랜잭션으로 하고,
 * 커밋된 뒤에 SSE 로 프론트에 알린다 — 저장 전에 알리면 프론트가 조회했을 때 아직 없는 결과가 된다.
 */
@Component
@RequiredArgsConstructor
public class SkinAnalysisCompletedConsumer {

    private final ObjectMapper objectMapper;
    private final SkinAnalysisCompletionService completion;
    private final SkinAnalysisSseRegistry sse;

    @KafkaListener(topics = AnalysisCompletedV1.TOPIC)
    public void consume(String payload) {
        AnalysisCompletedV1 event = objectMapper.readValue(payload, AnalysisCompletedV1.class);
        if (!AnalysisCompletedV1.EVENT_TYPE.equals(event.eventType())
                || event.schemaVersion() != AnalysisCompletedV1.SCHEMA_VERSION) {
            throw new IllegalArgumentException("Unsupported skin analysis completed contract");
        }
        completion.complete(event, payload);
        sse.complete(event.requestId(), payload);
    }
}
