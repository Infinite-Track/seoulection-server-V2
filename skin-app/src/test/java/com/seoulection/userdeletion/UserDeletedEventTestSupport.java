package com.seoulection.userdeletion;

import com.seoulection.TestcontainersConfiguration.SubscribedTopics;
import com.seoulection.skin.application.port.out.SkinAnalysisRawRepository;
import com.seoulection.skin.domain.entity.SkinAnalysisRaw;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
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

    /** 분석 원본(Mongo) + 그것을 가리키는 리포트(Postgres) — 실제 분석과 같은 연결 방식. @return 원본 id */
    static String insertAnalysis(JdbcTemplate jdbc, SkinAnalysisRawRepository raws, long userId) {
        String rawId = raws.save(new SkinAnalysisRaw(null, "test", null, null, Instant.now(),
                new org.bson.Document("score_info", new org.bson.Document("total_score", 70)), List.of("front"))).id();
        jdbc.update("""
                insert into skin_report (user_id, raw_id, provider, skin_type_code, categories, analyzed_at)
                values (?, ?, 'test', 'oily', '[]'::jsonb, ?)""",
                userId, rawId, Timestamp.from(Instant.now()));
        return rawId;
    }

    static void insertSurveyAnswer(JdbcTemplate jdbc, long userId) {
        jdbc.update("insert into survey_answer (user_id, question_key, codes, answered_at) values (?, 'CONCERN', '[]'::jsonb, ?)",
                userId, Timestamp.from(Instant.now()));
    }

    static long reportCount(JdbcTemplate jdbc, long userId) {
        return jdbc.queryForObject("select count(*) from skin_report where user_id = ?", Long.class, userId);
    }

    static void insertFeedback(JdbcTemplate jdbc, long userId) {
        jdbc.update("insert into feedback (user_id, source, message, created_at) values (?, 'MEMBER_RECOMMENDATION', 'good', now())",
                userId);
    }

    static long feedbackCount(JdbcTemplate jdbc, long userId) {
        return jdbc.queryForObject("select count(*) from feedback where user_id = ?", Long.class, userId);
    }

    static long answerCount(JdbcTemplate jdbc, long userId) {
        return jdbc.queryForObject("select count(*) from survey_answer where user_id = ?", Long.class, userId);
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
