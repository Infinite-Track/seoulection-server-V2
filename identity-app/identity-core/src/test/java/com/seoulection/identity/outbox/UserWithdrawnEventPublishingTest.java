package com.seoulection.identity.outbox;

import com.seoulection.identity.TestcontainersConfiguration;
import com.seoulection.identity.outbox.application.port.in.RelayOutboxUseCase;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.kafka.KafkaContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 탈퇴 → outbox → 릴레이 → <b>실제 브로커</b>까지. 받은 메시지를 계약 사본(test/resources/contracts)과 대조한다.
 *
 * <p>모킹 없이 Kafka 컨테이너에 보내고 raw 컨슈머(String 역직렬화)로 읽는다 — 소비자가 Python 이어도 읽히는 형식인지를
 * 보려면 Spring 의 JSON 역직렬화를 거치면 안 된다(그건 타입 헤더가 있어도 읽어 버린다).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class UserWithdrawnEventPublishingTest {

    private static final String TOPIC = "identity.user.withdrawn";
    private static final String PASSWORD = "pw123456";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired RelayOutboxUseCase relay;
    @Autowired KafkaContainer kafka;

    @BeforeEach
    void createTopic() throws Exception {
        // 운영과 같이 자동 생성에 기대지 않는다 — 토픽은 먼저 만든다.
        try (Admin admin = Admin.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers()))) {
            if (!admin.listTopics().names().get().contains(TOPIC)) {
                try {
                    admin.createTopics(List.of(new NewTopic(TOPIC, 3, (short) 1))).all().get();
                } catch (ExecutionException e) {
                    // 같은 컨테이너를 쓰는 다른 테스트가 먼저 만든 경우 — 이미 있으면 됐다.
                }
            }
        }
    }

    @Test
    @DisplayName("★ 탈퇴하면 같은 트랜잭션에서 outbox 에 쌓이고, 릴레이가 key=userId 로 계약대로 발행한다")
    void withdrawalIsPublishedPerContract() throws Exception {
        long userId = signUpAndWithdraw();

        Map<String, Object> row = jdbc.queryForMap(
                "select event_id, published_at from outbox_message where message_key = ?", String.valueOf(userId));
        assertThat(row.get("published_at")).as("릴레이 전에는 미발행이어야 한다").isNull();

        relayUntilPublished(userId);

        ConsumerRecord<String, String> record = consumeByKey(String.valueOf(userId));
        assertThat(record.headers().lastHeader("__TypeId__"))
                .as("Java 클래스 이름이 헤더로 새면 Python 소비자와 계약이 깨진다").isNull();

        JsonNode payload = objectMapper.readTree(record.value());
        assertThat(payload.isObject()).as("문자열로 한 번 더 감싸지면 안 된다: %s", record.value()).isTrue();
        assertMatchesSchema(payload);
        assertThat(payload.get("eventType").asString()).isEqualTo("USER_WITHDRAWN");
        assertThat(payload.get("schemaVersion").asInt()).isEqualTo(1);
        assertThat(payload.get("userId").asLong()).isEqualTo(userId);
        assertThat(UUID.fromString(payload.get("eventId").asString())).isEqualTo(row.get("event_id"));
        assertThat(Instant.parse(payload.get("occurredAt").asString())).isBeforeOrEqualTo(Instant.now());
    }

    /** 스키마 사본의 필드 목록과 정확히 같아야 한다 — 빠진 필드도(required), 모르는 필드도(additionalProperties=false) 안 된다. */
    private void assertMatchesSchema(JsonNode payload) throws Exception {
        JsonNode schema = objectMapper.readTree(
                new ClassPathResource("contracts/identity/user-withdrawn.v1.schema.json").getInputStream());
        Set<String> declared = new HashSet<>(schema.get("properties").propertyNames());
        Set<String> required = new HashSet<>();
        schema.get("required").forEach(n -> required.add(n.asString()));
        Set<String> actual = new HashSet<>(payload.propertyNames());

        assertThat(actual).as("스키마에 없는 필드").isSubsetOf(declared);
        assertThat(actual).as("스키마의 필수 필드").containsAll(required);
        assertThat(payload.get("userId").isIntegralNumber()).isTrue();
        assertThat(payload.get("schemaVersion").asInt()).isEqualTo(schema.get("properties").get("schemaVersion").get("const").asInt());
    }

    private void relayUntilPublished(long userId) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (System.nanoTime() < deadline) {
            relay.relayPending();
            Object publishedAt = jdbc.queryForObject(
                    "select published_at from outbox_message where message_key = ?", Object.class, String.valueOf(userId));
            if (publishedAt != null) {
                return;
            }
            Thread.sleep(200);
        }
        throw new AssertionError("30초 안에 발행되지 않았다: userId=" + userId);
    }

    private ConsumerRecord<String, String> consumeByKey(String key) {
        Map<String, Object> config = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(config)) {
            List<TopicPartition> partitions = consumer.partitionsFor(TOPIC).stream()
                    .map(p -> new TopicPartition(TOPIC, p.partition())).toList();
            consumer.assign(partitions);
            consumer.seekToBeginning(partitions);
            long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
            while (System.nanoTime() < deadline) {
                for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(500))) {
                    if (key.equals(record.key())) {
                        return record;
                    }
                }
            }
        }
        throw new AssertionError("토픽에서 key=" + key + " 메시지를 찾지 못했다");
    }

    private long signUpAndWithdraw() throws Exception {
        String email = "withdrawn-event-%s@b.com".formatted(System.nanoTime());
        mockMvc.perform(post("/api/v1/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s","nickname":"탈퇴","ageOver14":true,"birthYear":1998}""".formatted(email, PASSWORD)))
                .andExpect(status().isOk());
        JsonNode login = objectMapper.readTree(mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}""".formatted(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        mockMvc.perform(delete("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + login.get("accessToken").asString()))
                .andExpect(status().isNoContent());
        return login.get("user").get("id").asLong();
    }
}
