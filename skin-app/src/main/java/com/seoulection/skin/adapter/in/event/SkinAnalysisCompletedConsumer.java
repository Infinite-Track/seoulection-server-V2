package com.seoulection.skin.adapter.in.event;

import com.seoulection.contract.skin.AnalysisCompletedV1;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class SkinAnalysisCompletedConsumer {

    private final ObjectMapper objectMapper;
    private final SkinAnalysisRequestJpaRepository requests;
    private final SkinAnalysisSseRegistry sse;

    @KafkaListener(topics = AnalysisCompletedV1.TOPIC)
    public void consume(String payload) {
        AnalysisCompletedV1 event = objectMapper.readValue(payload, AnalysisCompletedV1.class);
        if (!AnalysisCompletedV1.EVENT_TYPE.equals(event.eventType())
                || event.schemaVersion() != AnalysisCompletedV1.SCHEMA_VERSION) {
            throw new IllegalArgumentException("Unsupported skin analysis completed contract");
        }

        var request = requests.findById(event.requestId())
                .orElseThrow(() -> new IllegalStateException(
                        "Unknown skin analysis request: " + event.requestId()));
        request.complete(event.status().name(), payload, event.occurredAt());
        requests.save(request);
        sse.complete(event.requestId(), payload);
    }
}
