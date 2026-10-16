package com.seoulection.skin.application.service;

import com.seoulection.contract.skin.AnalysisRequestedV1;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaEntity;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaRepository;
import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.port.out.SkinImageStorage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SkinAnalysisRequestServiceTest {

    private final SkinImageStorage storage = mock(SkinImageStorage.class);
    private final SkinAnalysisRequestJpaRepository requests = mock(SkinAnalysisRequestJpaRepository.class);
    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, Object> kafka = mock(KafkaTemplate.class);
    private final SkinAnalysisRequestService service = new SkinAnalysisRequestService(storage, requests, kafka);

    @Test
    void storesOwnershipBeforePublishingRequestedEvent() {
        var stored = List.of(
                new SkinImageStorage.StoredImage("front", "skin-bucket", "analysis/request/front"),
                new SkinImageStorage.StoredImage("left", "skin-bucket", "analysis/request/left"),
                new SkinImageStorage.StoredImage("right", "skin-bucket", "analysis/request/right"));
        when(storage.store(anyString(), any())).thenReturn(stored);
        when(requests.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(kafka.send(anyString(), anyString(), any()))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));

        var result = service.request(new SkinImageSet(new byte[]{1}, new byte[]{2}, new byte[]{3}), 42L, 0.91);

        var eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(kafka).send(org.mockito.ArgumentMatchers.eq(AnalysisRequestedV1.TOPIC),
                org.mockito.ArgumentMatchers.eq(result.requestId()), eventCaptor.capture());
        var event = (AnalysisRequestedV1) eventCaptor.getValue();
        assertThat(event.requestId()).isEqualTo(result.requestId());
        assertThat(event.userId()).isEqualTo("42");
        assertThat(event.images()).hasSize(3);
        assertThat(event.sharpness()).isEqualTo(0.91);
        assertThat(result.status()).isEqualTo("PENDING");
        verify(requests).saveAndFlush(any(SkinAnalysisRequestJpaEntity.class));
    }

    @Test
    void removesRequestAndImagesWhenKafkaPublishFails() {
        var stored = List.of(new SkinImageStorage.StoredImage(
                "front", "skin-bucket", "analysis/request/front"));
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
        when(storage.store(anyString(), any())).thenThrow(new RuntimeException("s3 unavailable"));

        assertThatThrownBy(() -> service.request(SkinImageSet.frontOnly(new byte[]{1}), 42L, null))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("s3 unavailable");

        verify(requests, never()).saveAndFlush(any());
        verify(kafka, never()).send(anyString(), anyString(), any());
    }
}
