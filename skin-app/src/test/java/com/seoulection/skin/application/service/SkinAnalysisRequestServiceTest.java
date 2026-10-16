package com.seoulection.skin.application.service;

import com.seoulection.contract.skin.AnalysisRequestedV1;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaEntity;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaRepository;
import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.dto.result.SkinAnalysisReportResult;
import com.seoulection.skin.application.port.out.SkinImageStorage;
import com.seoulection.skin.domain.exception.SkinAnalysisException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SkinAnalysisRequestServiceTest {

    private static final SkinAnalysisReportResult REPORT = new SkinAnalysisReportResult(
            77L, "중성", "normal", List.of(), List.of(), Instant.parse("2026-10-16T00:00:00Z"), null);

    private final SkinAnalysisService analysis = mock(SkinAnalysisService.class);
    private final SkinImageStorage storage = mock(SkinImageStorage.class);
    private final SkinAnalysisRequestJpaRepository requests = mock(SkinAnalysisRequestJpaRepository.class);
    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, Object> kafka = mock(KafkaTemplate.class);
    private final SkinAnalysisRequestService service = new SkinAnalysisRequestService(analysis, storage, requests, kafka);

    @Test
    @DisplayName("★ 동기 분석(AILabTools→원문→리포트)을 먼저 하고, 그 리포트 id 를 요청 행에 적은 뒤 발행한다 — 응답에 리포트 동봉")
    void analyzesFirstThenLinksReportAndPublishes() {
        var stored = List.of(
                new SkinImageStorage.StoredImage("front", "skin-bucket", "analysis/request/front"),
                new SkinImageStorage.StoredImage("left", "skin-bucket", "analysis/request/left"),
                new SkinImageStorage.StoredImage("right", "skin-bucket", "analysis/request/right"));
        when(analysis.analyze(any(), eq(42L), eq(0.91))).thenReturn(REPORT);
        when(storage.store(anyString(), any())).thenReturn(stored);
        when(requests.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(kafka.send(anyString(), anyString(), any()))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));

        var result = service.request(new SkinImageSet(new byte[]{1}, new byte[]{2}, new byte[]{3}), 42L, 0.91);

        var requestCaptor = ArgumentCaptor.forClass(SkinAnalysisRequestJpaEntity.class);
        verify(requests).saveAndFlush(requestCaptor.capture());
        assertThat(requestCaptor.getValue().getReportId()).as("요청 행이 리포트를 가리킨다").isEqualTo(77L);

        var eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(kafka).send(eq(AnalysisRequestedV1.TOPIC), eq(result.requestId()), eventCaptor.capture());
        var event = (AnalysisRequestedV1) eventCaptor.getValue();
        assertThat(event.requestId()).isEqualTo(result.requestId());
        assertThat(event.userId()).isEqualTo("42");
        assertThat(event.images()).hasSize(3);
        assertThat(event.sharpness()).isEqualTo(0.91);
        assertThat(result.status()).isEqualTo("PENDING");
        assertThat(result.report()).as("AILabTools 결과를 바로 돌려준다").isSameAs(REPORT);
    }

    @Test
    @DisplayName("동기 분석이 실패하면(한도 초과·얼굴 미검출) 사진 저장도 모델 요청도 만들지 않는다")
    void doesNothingWhenSynchronousAnalysisFails() {
        when(analysis.analyze(any(), anyLong(), any()))
                .thenThrow(new SkinAnalysisException(SkinAnalysisException.Reason.NO_FACE, "no face"));

        assertThatThrownBy(() -> service.request(SkinImageSet.frontOnly(new byte[]{1}), 42L, null))
                .isInstanceOf(SkinAnalysisException.class);

        verify(storage, never()).store(anyString(), any());
        verify(requests, never()).saveAndFlush(any());
        verify(kafka, never()).send(anyString(), anyString(), any());
    }

    @Test
    void removesRequestAndImagesWhenKafkaPublishFails() {
        var stored = List.of(new SkinImageStorage.StoredImage(
                "front", "skin-bucket", "analysis/request/front"));
        when(analysis.analyze(any(), anyLong(), any())).thenReturn(REPORT);
        when(storage.store(anyString(), any())).thenReturn(stored);
        when(requests.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(kafka.send(anyString(), anyString(), any()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("broker unavailable")));

        assertThatThrownBy(() -> service.request(SkinImageSet.frontOnly(new byte[]{1}), 42L, null))
                .isInstanceOf(IllegalStateException.class);

        verify(requests).deleteById(anyString());
        verify(storage).delete(stored);
    }

    @Test
    void doesNotCreateRequestWhenImageStorageFails() {
        when(analysis.analyze(any(), anyLong(), any())).thenReturn(REPORT);
        when(storage.store(anyString(), any())).thenThrow(new RuntimeException("s3 unavailable"));

        assertThatThrownBy(() -> service.request(SkinImageSet.frontOnly(new byte[]{1}), 42L, null))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("s3 unavailable");

        verify(requests, never()).saveAndFlush(any());
        verify(kafka, never()).send(anyString(), anyString(), any());
    }
}
