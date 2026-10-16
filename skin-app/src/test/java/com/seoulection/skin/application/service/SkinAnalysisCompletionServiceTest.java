package com.seoulection.skin.application.service;

import com.seoulection.contract.skin.AnalysisCompletedV1;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaEntity;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaRepository;
import com.seoulection.skin.application.port.out.SkinReportRepository;
import com.seoulection.skin.domain.vo.ModelAnalysisResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SkinAnalysisCompletionServiceTest {

    private static final Instant COMPLETED_AT = Instant.parse("2026-10-16T01:30:04Z");

    private final SkinAnalysisRequestJpaRepository requests = mock(SkinAnalysisRequestJpaRepository.class);
    private final SkinReportRepository reports = mock(SkinReportRepository.class);
    // 실제 ObjectMapper — 계약 레코드 → Map 변환(필드 이름이 스키마 그대로 남는지)이 검증 대상이다.
    private final SkinAnalysisCompletionService service =
            new SkinAnalysisCompletionService(requests, reports, new ObjectMapper());

    @Test
    @DisplayName("★ 성공 이벤트: 요청 상태를 갱신하고 요청이 가리키는 리포트에 모델 결과(부위 점수·지표·피부 나이)를 붙인다")
    void succeededEventAttachesModelResultToLinkedReport() {
        var request = new SkinAnalysisRequestJpaEntity("req-1", 42L, 77L);
        when(requests.findById("req-1")).thenReturn(Optional.of(request));

        service.complete(succeeded("req-1"), "payload");

        assertThat(request.getStatus()).isEqualTo("SUCCEEDED");
        assertThat(request.getResultPayload()).isEqualTo("payload");
        verify(requests).save(request);

        var captor = ArgumentCaptor.forClass(ModelAnalysisResult.class);
        verify(reports).attachModelResult(eq(77L), captor.capture());
        ModelAnalysisResult result = captor.getValue();
        assertThat(result.totalScore()).isEqualTo(71.0);
        assertThat(result.skinAge()).isEqualTo(34.8);
        assertThat(result.modelVersion()).isEqualTo("skin v2 2026-10-04");
        assertThat(result.completedAt()).isEqualTo(COMPLETED_AT);
        assertThat(result.regionScores()).containsEntry("forehead", 78.0).containsEntry("cheeks", 68.0);
        assertThat(result.metrics()).containsKeys("forehead", "glabella", "eyes", "cheeks");
    }

    @Test
    @DisplayName("실패 이벤트: 요청 상태만 바꾸고 리포트는 건드리지 않는다(AILabTools 결과가 그대로 프로필이다)")
    void failedEventOnlyUpdatesRequest() {
        var request = new SkinAnalysisRequestJpaEntity("req-1", 42L, 77L);
        when(requests.findById("req-1")).thenReturn(Optional.of(request));
        var event = new AnalysisCompletedV1(
                "evt-1", AnalysisCompletedV1.EVENT_TYPE, AnalysisCompletedV1.SCHEMA_VERSION, COMPLETED_AT, "req-1",
                AnalysisCompletedV1.AnalysisCompletedV1Status.FAILED,
                AnalysisCompletedV1.AnalysisCompletedV1FailureReason.NO_FACE,
                null, null, null, null, "skin v2 2026-10-04");

        service.complete(event, "payload");

        assertThat(request.getStatus()).isEqualTo("FAILED");
        verify(reports, never()).attachModelResult(anyLong(), any());
    }

    @Test
    @DisplayName("리포트가 연결되지 않은 옛 요청(V14 이전)은 요청 행에만 남기고 넘어간다")
    void succeededEventWithoutLinkedReportKeepsPayloadOnly() {
        var request = new SkinAnalysisRequestJpaEntity("req-1", 42L, null);
        when(requests.findById("req-1")).thenReturn(Optional.of(request));

        service.complete(succeeded("req-1"), "payload");

        assertThat(request.getStatus()).isEqualTo("SUCCEEDED");
        verify(reports, never()).attachModelResult(anyLong(), any());
    }

    @Test
    void unknownRequestIsAnError() {
        when(requests.findById("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.complete(succeeded("ghost"), "payload"))
                .isInstanceOf(IllegalStateException.class);
        verify(reports, never()).attachModelResult(anyLong(), any());
    }

    /** 계약 레포 examples/skin/analysis-completed.v1.succeeded.json 과 같은 값. */
    private static AnalysisCompletedV1 succeeded(String requestId) {
        return new AnalysisCompletedV1(
                "evt-1", AnalysisCompletedV1.EVENT_TYPE, AnalysisCompletedV1.SCHEMA_VERSION, COMPLETED_AT, requestId,
                AnalysisCompletedV1.AnalysisCompletedV1Status.SUCCEEDED, null,
                71.0,
                new AnalysisCompletedV1.AnalysisCompletedV1RegionScores(78.0, 74.0, 65.0, 68.0),
                new AnalysisCompletedV1.AnalysisCompletedV1Metrics(
                        new AnalysisCompletedV1.AnalysisCompletedV1MetricsForehead("2", "1"),
                        new AnalysisCompletedV1.AnalysisCompletedV1MetricsGlabella("1"),
                        new AnalysisCompletedV1.AnalysisCompletedV1MetricsEyes("2", 23.6),
                        new AnalysisCompletedV1.AnalysisCompletedV1MetricsCheeks(1325.0, "3", "1")),
                34.8, "skin v2 2026-10-04");
    }
}
