package com.seoulection.skin.application.service;

import com.seoulection.contract.skin.AnalysisExpiredV1;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinReportJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class SkinAnalysisExpirationScheduler {

    private final SkinReportJpaRepository reports;
    private final KafkaTemplate<String, Object> kafka;
    private final Clock clock = Clock.systemUTC();

    @Value("${skin.expiration.threshold}")
    private Duration threshold;
    @Value("${skin.expiration.reminder-interval}")
    private Duration reminderInterval;
    @Value("${skin.expiration.batch-size}")
    private int batchSize;

    @Scheduled(cron = "${skin.expiration.cron}", zone = "UTC")
    @Transactional
    public void publishExpiredAnalyses() {
        Instant now = clock.instant();
        var expired = reports.lockExpiredLatestReports(
                now.minus(threshold), now.minus(reminderInterval), batchSize);
        for (var report : expired) {
            int sequence = report.getExpiredReminderSequence() + 1;
            var event = new AnalysisExpiredV1(
                    UUID.randomUUID().toString(), AnalysisExpiredV1.EVENT_TYPE,
                    AnalysisExpiredV1.SCHEMA_VERSION, now,
                    report.getUserId().toString(), report.getId().toString(),
                    report.getAnalyzedAt(), Math.toIntExact(threshold.toDays()), sequence);
            try {
                kafka.send(AnalysisExpiredV1.TOPIC, event.userId(), event)
                        .get(10, TimeUnit.SECONDS);
            } catch (Exception exception) {
                throw new IllegalStateException(
                        "Failed to publish expired analysis for userId=" + report.getUserId(), exception);
            }
            report.markExpiredReminderSent(now);
        }
    }
}
