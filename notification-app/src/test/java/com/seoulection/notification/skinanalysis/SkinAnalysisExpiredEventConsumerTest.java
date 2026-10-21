package com.seoulection.notification.skinanalysis;

import com.seoulection.notification.TestcontainersConfiguration;
import com.seoulection.notification.TestcontainersConfiguration.SubscribedTopics;
import com.seoulection.notification.application.port.out.NotificationAudience;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.kafka.KafkaContainer;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

/**
 * 피부분석 만료 이벤트 → 실제 브로커 → 리스너 → 재알림 생성. 발행자(skin)와 같은 모양 — userId·lastReportId 가 <b>문자열</b>이다.
 *
 * <p>"만들지 않았다"는 기다려서는 확인할 수 없다. 그래서 <b>표지 메시지</b>를 뒤에 하나 더 보내고, 표지가 처리된 뒤에
 * 앞 메시지의 결과를 본다. 순서가 보장되도록 테스트의 메시지는 전부 <b>같은 파티션</b>으로 보낸다(key 가 달라도).
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class SkinAnalysisExpiredEventConsumerTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    @Autowired JdbcTemplate jdbc;
    @Autowired KafkaContainer kafka;

    @MockitoBean
    NotificationAudience audience;

    @Test
    @DisplayName("★ 만료 이벤트를 받으면 피부분석 화면으로 가는 재알림을 1건 만든다")
    void createsReminder() throws Exception {
        long userId = newUserId();
        given(audience.notifiableUserIds()).willReturn(List.of(userId));

        publishExpired(userId, "9", 1);

        awaitReminder(userId, "9", 1);
        Map<String, Object> row = jdbc.queryForMap(
                "select type, title, body, target_type, target_id from notification where user_id = ?", userId);
        assertThat(row.get("type")).isEqualTo("SKIN_ANALYSIS_REMINDER");
        assertThat(row.get("target_type")).isEqualTo("SKIN_ANALYSIS");
        assertThat(row.get("target_id")).isNull();
        assertThat(row.get("title")).isEqualTo("Your skin analysis is ready again");
        assertThat(row.get("body")).isEqualTo("It's been 14 days since your last analysis. See how your skin is doing now.");
    }

    @Test
    @DisplayName("🔴 같은 리포트·같은 순번이 새 eventId 로 다시 와도 알림은 1건이다")
    void sameReportAndSequence_isDeduplicated() throws Exception {
        long userId = newUserId();
        given(audience.notifiableUserIds()).willReturn(List.of(userId));

        publishExpired(userId, "9", 1);
        publishExpired(userId, "9", 1);
        publishExpired(userId, "9", 2);

        awaitReminder(userId, "9", 2);
        assertThat(reminderCount(userId)).isEqualTo(2);
    }

    @Test
    @DisplayName("🔴 3번째 재알림부터는 만들지 않는다 — 한 리포트에 2번까지만")
    void thirdReminderIsIgnored() throws Exception {
        long userId = newUserId();
        given(audience.notifiableUserIds()).willReturn(List.of(userId));

        publishExpired(userId, "9", 3);
        publishExpired(userId, "10", 1); // 표지

        awaitReminder(userId, "10", 1);
        assertThat(reminderCount(userId)).isEqualTo(1);
    }

    @Test
    @DisplayName("수신에 동의하지 않은 사용자에게는 만들지 않는다")
    void notConsented_isSkipped() throws Exception {
        long userId = newUserId();
        long marker = newUserId();
        // ⚠️ 스텁을 메시지 사이에 바꾸지 말 것 — 리스너는 비동기라 첫 메시지가 바뀐 스텁을 볼 수 있다.
        given(audience.notifiableUserIds()).willReturn(List.of(marker));

        publishExpired(userId, "9", 1);
        publishExpired(marker, "10", 1); // 표지

        awaitReminder(marker, "10", 1);
        assertThat(reminderCount(userId)).isZero();
    }

    private static long newUserId() {
        return ThreadLocalRandom.current().nextLong(1_000_000_000L, 2_000_000_000L);
    }

    private long reminderCount(long userId) {
        return jdbc.queryForObject(
                "select count(*) from notification where user_id = ? and type = 'SKIN_ANALYSIS_REMINDER'", Long.class, userId);
    }

    private void publishExpired(long userId, String reportId, int sequence) throws Exception {
        String payload = """
                {"eventId":"%s","eventType":"SKIN_ANALYSIS_EXPIRED","schemaVersion":1,"occurredAt":"%s",\
                "userId":"%d","lastReportId":"%s","lastAnalyzedAt":"2026-09-01T00:00:00Z","thresholdDays":14,"reminderSequence":%d}"""
                .formatted(UUID.randomUUID(), Instant.now(), userId, reportId, sequence);
        try (KafkaProducer<String, String> producer = new KafkaProducer<>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class))) {
            producer.send(new ProducerRecord<>(SubscribedTopics.SKIN_ANALYSIS_EXPIRED, 0, String.valueOf(userId), payload)).get();
        }
    }

    private void awaitReminder(long userId, String reportId, int sequence) throws InterruptedException {
        String eventKey = "skin-analysis-reminder:%s:%d".formatted(reportId, sequence);
        long deadline = System.nanoTime() + TIMEOUT.toNanos();
        while (System.nanoTime() < deadline) {
            Long count = jdbc.queryForObject(
                    "select count(*) from notification where user_id = ? and event_key = ?", Long.class, userId, eventKey);
            if (count == 1) {
                return;
            }
            Thread.sleep(200);
        }
        throw new AssertionError("피부분석 재알림이 만들어지지 않았다: userId=" + userId + " eventKey=" + eventKey);
    }
}
