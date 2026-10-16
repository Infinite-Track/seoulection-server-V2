package com.seoulection.skin.adapter.in.event;

import com.seoulection.contract.skin.AnalysisCompletedV1;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaEntity;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaRepository;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SkinAnalysisCompletedConsumerTest {

    @Test
    void savesCompletionBeforeForwardingToSse() {
        ObjectMapper mapper = mock(ObjectMapper.class);
        SkinAnalysisRequestJpaRepository requests = mock(SkinAnalysisRequestJpaRepository.class);
        SkinAnalysisSseRegistry sse = mock(SkinAnalysisSseRegistry.class);
        var consumer = new SkinAnalysisCompletedConsumer(mapper, requests, sse);
        var request = new SkinAnalysisRequestJpaEntity("req-1", 42L);
        var event = new AnalysisCompletedV1(
                "evt-1", AnalysisCompletedV1.EVENT_TYPE, AnalysisCompletedV1.SCHEMA_VERSION,
                Instant.parse("2026-10-16T00:00:00Z"), "req-1",
                AnalysisCompletedV1.AnalysisCompletedV1Status.FAILED,
                AnalysisCompletedV1.AnalysisCompletedV1FailureReason.NO_FACE,
                null, null, null, null, "skin-v2");
        when(mapper.readValue("payload", AnalysisCompletedV1.class)).thenReturn(event);
        when(requests.findById("req-1")).thenReturn(Optional.of(request));

        consumer.consume("payload");

        assertThat(request.getStatus()).isEqualTo("FAILED");
        assertThat(request.getResultPayload()).isEqualTo("payload");
        verify(requests).save(request);
        verify(sse).complete("req-1", "payload");
    }
}
