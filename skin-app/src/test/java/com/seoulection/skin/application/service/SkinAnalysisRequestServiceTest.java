package com.seoulection.skin.application.service;

import com.seoulection.common.ratelimit.RateLimitExceededException;
import com.seoulection.contract.skin.AnalysisRequestedV1;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaEntity;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaRepository;
import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.port.out.SkinImageStorage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SkinAnalysisRequestServiceTest {

    private final SkinAnalysisQuota quota = mock(SkinAnalysisQuota.class);
    private final SkinImageStorage storage = mock(SkinImageStorage.class);
    private final SkinAnalysisRequestJpaRepository requests = mock(SkinAnalysisRequestJpaRepository.class);
    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, Object> kafka = mock(KafkaTemplate.class);
    private final ShadowSkinAnalysisService shadow = mock(ShadowSkinAnalysisService.class);
    private final SkinAnalysisRequestService service =
            new SkinAnalysisRequestService(quota, storage, requests, kafka, shadow);

    private static final List<SkinImageStorage.StoredImage> STORED = List.of(
            new SkinImageStorage.StoredImage("front", "skin-bucket", "analysis/request/front"),
            new SkinImageStorage.StoredImage("left", "skin-bucket", "analysis/request/left"),
            new SkinImageStorage.StoredImage("right", "skin-bucket", "analysis/request/right"));

    private void publishSucceeds() {
        when(storage.store(anyString(), any())).thenReturn(STORED);
        when(requests.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(kafka.send(anyString(), anyString(), any()))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));
    }

    @Test
    @DisplayName("★ 횟수를 세고 → 사진 저장 → 요청 행(PENDING, 선명도) 커밋 → 발행 → 그림자 분석 예약. 리포트는 만들지 않는다")
    void countsStoresPublishesThenSubmitsShadow() {
        publishSucceeds();
        var images = new SkinImageSet(new byte[]{1}, new byte[]{2}, new byte[]{3});

        var result = service.request(images, 42L, 0.91);

        verify(quota).consume(42L);
        var requestCaptor = ArgumentCaptor.forClass(SkinAnalysisRequestJpaEntity.class);
        verify(requests).saveAndFlush(requestCaptor.capture());
        assertThat(requestCaptor.getValue().getStatus()).isEqualTo("PENDING");
        assertThat(requestCaptor.getValue().getPhotoSharpness()).isEqualTo(0.91);
        assertThat(requestCaptor.getValue().getReportId()).as("리포트는 완료 이벤트가 만든다").isNull();
        assertThat(requestCaptor.getValue().getPoses()).containsExactly("front", "left", "right");

        var eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(kafka).send(eq(AnalysisRequestedV1.TOPIC), eq(result.requestId()), eventCaptor.capture());
        var event = (AnalysisRequestedV1) eventCaptor.getValue();
        assertThat(event.requestId()).isEqualTo(result.requestId());
        assertThat(event.userId()).isEqualTo("42");
        assertThat(event.images()).as("계약 0.7.0 — 방향 키 객체, 값은 s3:// URI").isEqualTo(new AnalysisRequestedV1.AnalysisRequestedV1Images(
                "s3://skin-bucket/analysis/request/front",
                "s3://skin-bucket/analysis/request/left",
                "s3://skin-bucket/analysis/request/right"));

        verify(shadow).submit(result.requestId(), images);
        assertThat(result.status()).isEqualTo("PENDING");
        assertThat(result.report()).isNull();
        verify(quota, never()).refund(anyLong(), anyString());
    }

    @Test
    @DisplayName("한도를 넘기면 사진도 저장하지 않고 발행도 하지 않는다")
    void doesNothingWhenQuotaExceeded() {
        doThrow(new RateLimitExceededException("limit", Duration.ofDays(1), "over"))
                .when(quota).consume(42L);

        assertThatThrownBy(() -> service.request(SkinImageSet.frontOnly(new byte[]{1}), 42L, null))
                .isInstanceOf(RateLimitExceededException.class);

        verify(storage, never()).store(anyString(), any());
        verify(kafka, never()).send(anyString(), anyString(), any());
        verify(shadow, never()).submit(anyString(), any());
    }

    @Test
    @DisplayName("발행이 실패하면 요청 행·사진을 되돌리고 횟수도 돌려준다")
    void removesRequestImagesAndRefundsWhenKafkaPublishFails() {
        when(storage.store(anyString(), any())).thenReturn(STORED);
        when(requests.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(kafka.send(anyString(), anyString(), any()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("broker unavailable")));

        assertThatThrownBy(() -> service.request(SkinImageSet.frontOnly(new byte[]{1}), 42L, null))
                .isInstanceOf(IllegalStateException.class);

        verify(requests).deleteById(anyString());
        verify(storage).delete(STORED);
        verify(quota).refund(eq(42L), anyString());
        verify(shadow, never()).submit(anyString(), any());
    }

    @Test
    @DisplayName("사진 저장이 실패하면 요청 행을 만들지 않고 횟수를 돌려준다")
    void refundsAndDoesNotCreateRequestWhenImageStorageFails() {
        when(storage.store(anyString(), any())).thenThrow(new RuntimeException("s3 unavailable"));

        assertThatThrownBy(() -> service.request(SkinImageSet.frontOnly(new byte[]{1}), 42L, null))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("s3 unavailable");

        verify(requests, never()).saveAndFlush(any());
        verify(kafka, never()).send(anyString(), anyString(), any());
        verify(quota).refund(eq(42L), anyString());
    }
}
