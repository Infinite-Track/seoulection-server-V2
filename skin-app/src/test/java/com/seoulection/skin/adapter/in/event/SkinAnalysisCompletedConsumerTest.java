package com.seoulection.skin.adapter.in.event;

import com.seoulection.contract.skin.AnalysisCompletedV1;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaEntity;
import com.seoulection.skin.application.service.SkinAnalysisCompletionService;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SkinAnalysisCompletedConsumerTest {

    @Test
    void savesCompletionBeforeForwardingToSse() {
        ObjectMapper mapper = mock(ObjectMapper.class);
        SkinAnalysisCompletionService completion = mock(SkinAnalysisCompletionService.class);
        SkinAnalysisSseRegistry sse = mock(SkinAnalysisSseRegistry.class);
        var consumer = new SkinAnalysisCompletedConsumer(mapper, completion, sse);
        var event = new AnalysisCompletedV1(
                "evt-1", AnalysisCompletedV1.EVENT_TYPE, AnalysisCompletedV1.SCHEMA_VERSION,
                Instant.parse("2026-10-16T00:00:00Z"), "req-1",
                AnalysisCompletedV1.AnalysisCompletedV1Status.FAILED,
                AnalysisCompletedV1.AnalysisCompletedV1FailureReason.NO_FACE,
                null, null, null, null, "skin-v2");
        when(mapper.readValue("payload", AnalysisCompletedV1.class)).thenReturn(event);
        var request = new SkinAnalysisRequestJpaEntity("req-1", 42L, null, java.util.List.of("front"));
        request.fail("NO_FACE", "{\"status\":\"FAILED\"}", Instant.parse("2026-10-16T00:00:00Z"));
        when(completion.complete(event, "payload")).thenReturn(request);

        consumer.consume("payload");

        // 저장(커밋)이 먼저, 알림이 나중 — 순서가 바뀌면 프론트가 조회했을 때 결과가 아직 없다.
        // 프론트에는 이벤트 원문이 아니라 완료 서비스가 만든 본문을 보낸다.
        InOrder order = inOrder(completion, sse);
        order.verify(completion).complete(event, "payload");
        order.verify(sse).complete("req-1", "{\"status\":\"FAILED\"}");
    }
}
