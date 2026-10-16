package com.seoulection.userdeletion;

import com.seoulection.TestcontainersConfiguration.SubscribedTopics;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;

/** 회원 탈퇴 소비 테스트 공용 — 발행자(identity)와 같은 형식(타입 헤더 없는 순수 JSON, key=userId 문자열)으로 보낸다. */
final class UserDeletedEventTestSupport {

    private UserDeletedEventTestSupport() {
    }

    /** 컨텍스트를 공유하는 테스트끼리 겹치지 않는 사용자 번호. */
    static long newUserId() {
        return ThreadLocalRandom.current().nextLong(1_000_000_000L, 2_000_000_000L);
    }

    static void publishUserDeleted(String bootstrapServers, long userId) throws Exception {
        String payload = """
                {"eventId":"%s","eventType":"USER_DELETED","schemaVersion":1,"occurredAt":"%s","userId":%d}"""
                .formatted(UUID.randomUUID(), Instant.now(), userId);
        try (KafkaProducer<String, String> producer = new KafkaProducer<>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class))) {
            producer.send(new ProducerRecord<>(SubscribedTopics.USER_DELETED, String.valueOf(userId), payload)).get();
        }
    }

    static void insertLike(JdbcTemplate jdbc, long userId, String productId) {
        jdbc.update("insert into product_like (user_id, product_id, created_at) values (?, ?, ?)",
                userId, productId, Timestamp.from(Instant.now()));
    }

    static long insertEvent(JdbcTemplate jdbc, long userId, String productId) {
        return jdbc.queryForObject("""
                insert into product_event (user_id, product_id, event_type, source, created_at)
                values (?, ?, 'VIEWED', 'HOME', ?) returning id""",
                Long.class, userId, productId, Timestamp.from(Instant.now()));
    }

    static long likeCount(JdbcTemplate jdbc, long userId) {
        return jdbc.queryForObject("select count(*) from product_like where user_id = ?", Long.class, userId);
    }

    static long eventCount(JdbcTemplate jdbc, long userId) {
        return jdbc.queryForObject("select count(*) from product_event where user_id = ?", Long.class, userId);
    }

    static void awaitTrue(BooleanSupplier condition, Duration timeout, String message) throws InterruptedException {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(200);
        }
        throw new AssertionError(message);
    }
}
