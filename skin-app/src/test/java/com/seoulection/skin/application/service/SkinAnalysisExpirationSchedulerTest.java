package com.seoulection.skin.application.service;

import com.seoulection.contract.skin.AnalysisExpiredV1;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinReportJpaEntity;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinReportJpaRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SkinAnalysisExpirationSchedulerTest {

    @Test
    void publishesNextReminderAndMarksReport() {
        SkinReportJpaRepository reports = mock(SkinReportJpaRepository.class);
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, Object> kafka = mock(KafkaTemplate.class);
        SkinReportJpaEntity report = mock(SkinReportJpaEntity.class);
        when(report.getId()).thenReturn(9L);
        when(report.getUserId()).thenReturn(42L);
        when(report.getAnalyzedAt()).thenReturn(Instant.parse("2026-09-01T00:00:00Z"));
        when(report.getExpiredReminderSequence()).thenReturn(1);
        when(reports.lockExpiredLatestReports(any(), any(), anyInt())).thenReturn(List.of(report));
        when(kafka.send(anyString(), anyString(), any()))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));
        var scheduler = new SkinAnalysisExpirationScheduler(reports, kafka);
        ReflectionTestUtils.setField(scheduler, "threshold", Duration.ofDays(14));
        ReflectionTestUtils.setField(scheduler, "reminderInterval", Duration.ofDays(7));
        ReflectionTestUtils.setField(scheduler, "batchSize", 100);

        scheduler.publishExpiredAnalyses();

        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(kafka).send(org.mockito.ArgumentMatchers.eq(AnalysisExpiredV1.TOPIC),
                org.mockito.ArgumentMatchers.eq("42"), eventCaptor.capture());
        var event = (AnalysisExpiredV1) eventCaptor.getValue();
        assertThat(event.lastReportId()).isEqualTo("9");
        assertThat(event.thresholdDays()).isEqualTo(14);
        assertThat(event.reminderSequence()).isEqualTo(2);
        verify(report).markExpiredReminderSent(any());
    }
}
