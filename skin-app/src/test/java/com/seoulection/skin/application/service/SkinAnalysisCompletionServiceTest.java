package com.seoulection.skin.application.service;

import com.seoulection.contract.skin.AnalysisCompletedV1;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaEntity;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaRepository;
import com.seoulection.skin.application.port.out.SkinAnalysisRawRepository;
import com.seoulection.skin.application.port.out.SkinReportRepository;
import com.seoulection.skin.domain.entity.SkinAnalysisRaw;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.vo.CategoryScore;
import com.seoulection.survey.application.dto.result.SurveyDerivedInput;
import com.seoulection.survey.application.service.SurveyFeatureResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SkinAnalysisCompletionServiceTest {

    private static final Instant COMPLETED_AT = Instant.parse("2026-10-16T01:30:04Z");
    private static final String PAYLOAD = "{\"requestId\":\"req-1\",\"status\":\"SUCCEEDED\",\"totalScore\":71,\"regionScores\":{\"forehead\":78},\"metrics\":{\"forehead\":{\"wrinkleGrade\":\"2\"}}}";

    private final SkinAnalysisRequestJpaRepository requests = mock(SkinAnalysisRequestJpaRepository.class);
    private final SkinAnalysisRawRepository raws = mock(SkinAnalysisRawRepository.class);
    private final SkinReportRepository reports = mock(SkinReportRepository.class);
    private final SurveyFeatureResolver surveys = mock(SurveyFeatureResolver.class);
    private final SkinScoreCombiner combiner = mock(SkinScoreCombiner.class);
    private final SkinAnalysisQuota quota = mock(SkinAnalysisQuota.class);
    // 실제 ObjectMapper — SSE 본문이 JSON 으로 직렬화되는지가 검증 대상이다.
    private final SkinAnalysisCompletionService service = new SkinAnalysisCompletionService(
            requests, raws, reports, surveys, combiner, new ModelReportMapper(), quota, new ObjectMapper());

    @BeforeEach
    void setUp() {
        when(requests.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(raws.save(any())).thenAnswer(invocation -> {
            SkinAnalysisRaw raw = invocation.getArgument(0);
            return new SkinAnalysisRaw("raw-9", raw.provider(), raw.modelVersion(), raw.requestId(),
                    raw.analyzedAt(), raw.rawResponse(), raw.poses());
        });
        when(reports.save(any())).thenAnswer(invocation -> {
            SkinReport r = invocation.getArgument(0);
            return new SkinReport(77L, r.userId(), r.rawId(), r.provider(), r.modelVersion(), r.skinTypeCode(),
                    r.categories(), r.analyzedAt(), r.photoSharpness());
        });
        when(combiner.combine(anyList(), any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    @DisplayName("★ 성공 이벤트: 모델 원문을 Mongo 에, provider=model 리포트를 Postgres 에 만들고 요청 행에 잇는다")
    void succeededEventCreatesRawAndReport() {
        var request = new SkinAnalysisRequestJpaEntity("req-1", 42L, 0.9, List.of("front", "left", "right"));
        when(requests.findById("req-1")).thenReturn(Optional.of(request));
        when(surveys.resolve(42L)).thenReturn(new SurveyDerivedInput(List.of(), List.of(), "combination"));

        service.complete(succeeded("req-1"), PAYLOAD);

        var rawCaptor = ArgumentCaptor.forClass(SkinAnalysisRaw.class);
        verify(raws).save(rawCaptor.capture());
        SkinAnalysisRaw raw = rawCaptor.getValue();
        assertThat(raw.provider()).isEqualTo("model");
        assertThat(raw.modelVersion()).isEqualTo("skin v2 2026-10-04");
        assertThat(raw.requestId()).isEqualTo("req-1");
        assertThat(raw.poses()).as("모델이 실제로 쓴 방향(usedViews)").containsExactly("front", "left");
        assertThat(raw.rawResponse().get("regionScores")).as("이벤트 본문 통째 — 부위별 결과는 원문에만 남는다").isNotNull();

        var reportCaptor = ArgumentCaptor.forClass(SkinReport.class);
        verify(reports).save(reportCaptor.capture());
        SkinReport report = reportCaptor.getValue();
        assertThat(report.userId()).isEqualTo(42L);
        assertThat(report.rawId()).isEqualTo("raw-9");
        assertThat(report.provider()).isEqualTo("model");
        assertThat(report.modelVersion()).isEqualTo("skin v2 2026-10-04");
        assertThat(report.skinTypeCode()).as("피부 타입은 설문에서").isEqualTo("combination");
        assertThat(report.photoSharpness()).isEqualTo(0.9);
        assertThat(report.analyzedAt()).isEqualTo(COMPLETED_AT);
        assertThat(report.categories()).extracting(CategoryScore::key)
                .containsExactly("pores_score", "wrinkle_score", "melanin_score");

        assertThat(request.getStatus()).isEqualTo("SUCCEEDED");
        assertThat(request.getReportId()).isEqualTo(77L);
        assertThat(request.getResultPayload())
                .contains("\"status\":\"SUCCEEDED\"")
                .contains("\"skinReportId\":77")
                .contains("\"label\":\"Pores\"")
                .contains("\"topConcerns\"");
        verify(quota, never()).refund(anyLong(), anyString());
    }

    @Test
    @DisplayName("★ 워커가 보내는 모양(봉투·occurredAt·usedViews 없음)도 리포트를 만들고, 분석 시각은 받은 시각·방향은 요청 그대로")
    void workerShapedEventWithoutEnvelopeCreatesReport() {
        var request = new SkinAnalysisRequestJpaEntity("req-1", 42L, null, List.of("front", "left", "right"));
        when(requests.findById("req-1")).thenReturn(Optional.of(request));
        when(surveys.resolve(42L)).thenReturn(new SurveyDerivedInput(List.of(), List.of(), null));
        Instant before = Instant.now();

        service.complete(succeededFromWorker("req-1"), PAYLOAD);

        var rawCaptor = ArgumentCaptor.forClass(SkinAnalysisRaw.class);
        verify(raws).save(rawCaptor.capture());
        assertThat(rawCaptor.getValue().poses()).containsExactly("front", "left", "right");
        var reportCaptor = ArgumentCaptor.forClass(SkinReport.class);
        verify(reports).save(reportCaptor.capture());
        assertThat(reportCaptor.getValue().analyzedAt()).isBetween(before, Instant.now());
        assertThat(request.getStatus()).isEqualTo("SUCCEEDED");
    }

    @Test
    @DisplayName("설문의 피부 타입이 '모름'이거나 없으면 리포트의 피부 타입은 비운다")
    void unknownSurveySkinTypeIsStoredAsNull() {
        var request = new SkinAnalysisRequestJpaEntity("req-1", 42L, null, List.of("front"));
        when(requests.findById("req-1")).thenReturn(Optional.of(request));
        when(surveys.resolve(42L)).thenReturn(new SurveyDerivedInput(List.of(), List.of(), "not_sure"));

        service.complete(succeeded("req-1"), PAYLOAD);

        var reportCaptor = ArgumentCaptor.forClass(SkinReport.class);
        verify(reports).save(reportCaptor.capture());
        assertThat(reportCaptor.getValue().skinTypeCode()).isNull();
        assertThat(request.getResultPayload()).contains("\"skinTypeCode\":null");
    }

    @Test
    @DisplayName("★ 실패 이벤트: 리포트를 만들지 않고 실패 코드를 남기며 횟수를 돌려준다")
    void failedEventRecordsReasonAndRefundsQuota() {
        var request = new SkinAnalysisRequestJpaEntity("req-1", 42L, null, List.of("front"));
        when(requests.findById("req-1")).thenReturn(Optional.of(request));

        service.complete(failed("req-1"), "payload");

        assertThat(request.getStatus()).isEqualTo("FAILED");
        assertThat(request.getFailureReason()).isEqualTo("NO_FACE");
        assertThat(request.getResultPayload()).contains("\"status\":\"FAILED\"").contains("\"failureReason\":\"NO_FACE\"");
        verify(reports, never()).save(any());
        verify(raws, never()).save(any());
        verify(quota).refund(42L, "NO_FACE");
    }

    @Test
    @DisplayName("같은 완료 이벤트가 두 번 오면(최소 1회 전달) 두 번째는 건너뛴다 — 리포트를 두 번 만들지 않는다")
    void duplicateEventIsIgnored() {
        var request = new SkinAnalysisRequestJpaEntity("req-1", 42L, null, List.of("front"));
        request.succeed(77L, "first", COMPLETED_AT);
        when(requests.findById("req-1")).thenReturn(Optional.of(request));

        var returned = service.complete(succeeded("req-1"), PAYLOAD);

        assertThat(returned.getResultPayload()).isEqualTo("first");
        verify(reports, never()).save(any());
        verify(requests, never()).save(any());
    }

    @Test
    void unknownRequestIsAnError() {
        when(requests.findById("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.complete(succeeded("ghost"), PAYLOAD))
                .isInstanceOf(IllegalStateException.class);
        verify(raws, never()).save(any());
    }

    /** 계약 레포 examples/skin/analysis-completed.v1.succeeded.json 의 metrics. occurredAt·usedViews 는 이 테스트용으로 싣는다. */
    private static AnalysisCompletedV1 succeeded(String requestId) {
        return new AnalysisCompletedV1(
                "evt-1", AnalysisCompletedV1.EVENT_TYPE, AnalysisCompletedV1.SCHEMA_VERSION, COMPLETED_AT, requestId,
                AnalysisCompletedV1.AnalysisCompletedV1Status.SUCCEEDED, null, null,
                71, Map.of("forehead", 78), ModelReportMapperTest.sampleMetrics(), 34.8,
                "skin v2 2026-10-04",
                List.of(AnalysisCompletedV1.AnalysisCompletedV1UsedViewsItem.front,
                        AnalysisCompletedV1.AnalysisCompletedV1UsedViewsItem.left));
    }

    /** 워커가 실제로 보내는 모양 — 봉투·usedViews 없음. */
    private static AnalysisCompletedV1 succeededFromWorker(String requestId) {
        return new AnalysisCompletedV1(
                null, null, null, null, requestId,
                AnalysisCompletedV1.AnalysisCompletedV1Status.SUCCEEDED, null, null,
                71, Map.of("forehead", 78), ModelReportMapperTest.sampleMetrics(), 34.8,
                "skin v2 2026-10-04", null);
    }

    private static AnalysisCompletedV1 failed(String requestId) {
        return new AnalysisCompletedV1(
                "evt-1", AnalysisCompletedV1.EVENT_TYPE, AnalysisCompletedV1.SCHEMA_VERSION, COMPLETED_AT, requestId,
                AnalysisCompletedV1.AnalysisCompletedV1Status.FAILED,
                AnalysisCompletedV1.AnalysisCompletedV1FailureReason.NO_FACE, "얼굴을 찾지 못함",
                null, null, null, null, "skin v2 2026-10-04", null);
    }
}
