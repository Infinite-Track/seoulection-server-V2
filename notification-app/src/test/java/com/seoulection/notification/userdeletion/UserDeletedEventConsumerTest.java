package com.seoulection.notification.userdeletion;

import com.seoulection.notification.TestcontainersConfiguration;
import com.seoulection.notification.TestcontainersConfiguration.SubscribedTopics;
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
import org.testcontainers.kafka.KafkaContainer;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 회원 탈퇴 이벤트 → 실제 브로커 → 리스너 → 기기 등록·알림 삭제. 발행자와 같은 형식(타입 헤더 없는 순수 JSON)으로 보낸다.
 * (재시도 정책은 공통 계약 팩토리라 product 의 {@code UserDeletedEventRetryTest} 가 지킨다.)
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class UserDeletedEventConsumerTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    @Autowired JdbcTemplate jdbc;
    @Autowired KafkaContainer kafka;

    @Test
    @DisplayName("★ 탈퇴 이벤트를 받으면 기기 등록(해제된 것 포함)과 알림을 지운다 — 남의 데이터는 그대로")
    void erasesDevicesAndNotifications() throws Exception {
        long deleted = newUserId();
        long other = newUserId();
        insertDevice(deleted, false);
        insertDevice(deleted, true);
        insertNotification(deleted);
        insertDevice(other, false);
        insertNotification(other);

        publishUserDeleted(deleted);

        awaitErased(deleted);
        assertThat(deviceCount(other)).isEqualTo(1);
        assertThat(notificationCount(other)).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 탈퇴가 두 번 와도(최소 1회 발행) 문제없이 처리되고 다음 메시지로 넘어간다")
    void duplicateDeliveryIsHarmless() throws Exception {
        long deleted = newUserId();
        long next = newUserId();
        insertDevice(deleted, false);
        insertDevice(next, false);

        publishUserDeleted(deleted);
        publishUserDeleted(deleted);
        publishUserDeleted(next);

        awaitErased(deleted);
        awaitErased(next);
    }

    private static long newUserId() {
        return ThreadLocalRandom.current().nextLong(1_000_000_000L, 2_000_000_000L);
    }

    private void insertDevice(long userId, boolean revoked) {
        jdbc.update("insert into device_registration (user_id, device_token, platform, revoked_at, created_at) values (?, ?, 'ANDROID', ?, ?)",
                userId, "token-" + UUID.randomUUID(), revoked ? Timestamp.from(Instant.now()) : null, Timestamp.from(Instant.now()));
    }

    private void insertNotification(long userId) {
        jdbc.update("""
                insert into notification (user_id, type, event_key, title, body, created_at)
                values (?, 'NEW_PRODUCTS', ?, '새 상품', '새 상품이 들어왔어요', ?)""",
                userId, "event-" + UUID.randomUUID(), Timestamp.from(Instant.now()));
    }

    private long deviceCount(long userId) {
        return jdbc.queryForObject("select count(*) from device_registration where user_id = ?", Long.class, userId);
    }

    private long notificationCount(long userId) {
        return jdbc.queryForObject("select count(*) from notification where user_id = ?", Long.class, userId);
    }

    private void publishUserDeleted(long userId) throws Exception {
        String payload = """
                {"eventId":"%s","eventType":"USER_DELETED","schemaVersion":1,"occurredAt":"%s","userId":%d}"""
                .formatted(UUID.randomUUID(), Instant.now(), userId);
        try (KafkaProducer<String, String> producer = new KafkaProducer<>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class))) {
            producer.send(new ProducerRecord<>(SubscribedTopics.USER_DELETED, String.valueOf(userId), payload)).get();
        }
    }

    private void awaitErased(long userId) throws InterruptedException {
        long deadline = System.nanoTime() + TIMEOUT.toNanos();
        while (System.nanoTime() < deadline) {
            if (deviceCount(userId) == 0 && notificationCount(userId) == 0) {
                return;
            }
            Thread.sleep(200);
        }
        throw new AssertionError("탈퇴 회원의 데이터가 정리되지 않았다: userId=" + userId);
    }
}
