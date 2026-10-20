package com.seoulection.skin.adapter.in.event;

import com.seoulection.contract.skin.AnalysisCompletedV1;
import com.seoulection.skin.application.service.SkinAnalysisCompletionService;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SkinAnalysisCompletedConsumerTest {

    @Test
    void savesCompletionWithRawPayload() {
        ObjectMapper mapper = mock(ObjectMapper.class);
        SkinAnalysisCompletionService completion = mock(SkinAnalysisCompletionService.class);
        var consumer = new SkinAnalysisCompletedConsumer(mapper, completion);
        var event = new AnalysisCompletedV1(
                "evt-1", AnalysisCompletedV1.EVENT_TYPE, AnalysisCompletedV1.SCHEMA_VERSION,
                Instant.parse("2026-10-16T00:00:00Z"), "req-1",
                AnalysisCompletedV1.AnalysisCompletedV1Status.FAILED,
                AnalysisCompletedV1.AnalysisCompletedV1FailureReason.NO_FACE, null,
                null, null, null, null, "skin-v2", null);
        when(mapper.readValue("payload", AnalysisCompletedV1.class)).thenReturn(event);

        consumer.consume("payload");

        // 저장만 한다 — 프론트는 상태 조회를 폴링해 저장된 본문을 가져간다. 모델 원문(payload)도 함께 넘긴다.
        verify(completion).complete(event, "payload");
    }

    @Test
    void acceptsWorkerMessageWithoutEnvelopeButRejectsForeignEventType() {
        ObjectMapper mapper = mock(ObjectMapper.class);
        SkinAnalysisCompletionService completion = mock(SkinAnalysisCompletionService.class);
        SkinAnalysisSseRegistry sse = mock(SkinAnalysisSseRegistry.class);
        var consumer = new SkinAnalysisCompletedConsumer(mapper, completion, sse);
        var fromWorker = new AnalysisCompletedV1(
                null, null, null, null, "req-1",
                AnalysisCompletedV1.AnalysisCompletedV1Status.FAILED,
                AnalysisCompletedV1.AnalysisCompletedV1FailureReason.MODEL_ERROR, "요청 처리 중 예외",
                null, null, null, null, "skin v2 2026-10-04", null);
        var foreign = new AnalysisCompletedV1(
                null, "SOMETHING_ELSE", null, null, "req-2",
                AnalysisCompletedV1.AnalysisCompletedV1Status.FAILED, null, null,
                null, null, null, null, null, null);
        when(mapper.readValue("worker", AnalysisCompletedV1.class)).thenReturn(fromWorker);
        when(mapper.readValue("foreign", AnalysisCompletedV1.class)).thenReturn(foreign);
        var request = new SkinAnalysisRequestJpaEntity("req-1", 42L, null, java.util.List.of("front"));
        request.fail("MODEL_ERROR", "{\"status\":\"FAILED\"}", Instant.parse("2026-10-16T00:00:00Z"));
        when(completion.complete(fromWorker, "worker")).thenReturn(request);

        consumer.consume("worker");
        org.mockito.Mockito.verify(sse).complete("req-1", "{\"status\":\"FAILED\"}");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> consumer.consume("foreign"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void parsesRealWorkerPayloads() {
        var json = tools.jackson.databind.json.JsonMapper.builder().build();
        // 운영 워커가 2026-10-21 에 실제로 보낸 실패 메시지(봉투 없음).
        var failed = json.readValue("""
                {"requestId": "6d5bafba-03fc-4027-8b22-1ae8f62797f6", "status": "FAILED", "failureReason": "MODEL_ERROR",
                 "failureDetail": "요청 처리 중 예외", "totalScore": null, "regionScores": null, "metrics": null,
                 "skinAge": null, "modelVersion": "skin v2 2026-10-04"}""", AnalysisCompletedV1.class);
        org.assertj.core.api.Assertions.assertThat(failed.failureReason())
                .isEqualTo(AnalysisCompletedV1.AnalysisCompletedV1FailureReason.MODEL_ERROR);
        org.assertj.core.api.Assertions.assertThat(failed.eventType()).isNull();

        var succeeded = json.readValue("""
                {"requestId": "req-1", "status": "SUCCEEDED", "failureReason": null, "failureDetail": null,
                 "totalScore": 71, "regionScores": {"forehead": 78, "rightCheek": null},
                 "metrics": {"forehead": {"wrinkleGrade": "2", "pigmentGrade": "1"},
                             "leftCheek": {"poreCount": 1325, "poreGrade": "3", "pigmentGrade": "1"}, "rightCheek": null},
                 "skinAge": 34.8, "modelVersion": "skin v2 2026-10-04"}""", AnalysisCompletedV1.class);
        org.assertj.core.api.Assertions.assertThat(succeeded.totalScore()).isEqualTo(71);
        org.assertj.core.api.Assertions.assertThat(succeeded.metrics().get("leftCheek").poreGrade()).isEqualTo("3");
        org.assertj.core.api.Assertions.assertThat(succeeded.metrics()).containsEntry("rightCheek", null);
    }
}
