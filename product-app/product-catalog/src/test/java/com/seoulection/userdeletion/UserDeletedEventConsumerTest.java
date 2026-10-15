package com.seoulection.userdeletion;

import com.seoulection.TestcontainersConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.kafka.KafkaContainer;

import java.time.Duration;

import static com.seoulection.userdeletion.UserDeletedEventTestSupport.awaitTrue;
import static com.seoulection.userdeletion.UserDeletedEventTestSupport.eventCount;
import static com.seoulection.userdeletion.UserDeletedEventTestSupport.insertEvent;
import static com.seoulection.userdeletion.UserDeletedEventTestSupport.insertLike;
import static com.seoulection.userdeletion.UserDeletedEventTestSupport.likeCount;
import static com.seoulection.userdeletion.UserDeletedEventTestSupport.newUserId;
import static com.seoulection.userdeletion.UserDeletedEventTestSupport.publishUserDeleted;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 회원 탈퇴 이벤트 → 실제 브로커 → 리스너 → DB. 발행자와 같은 형식(타입 헤더 없는 순수 JSON)으로 보낸다 —
 * 공통 기본 역직렬화(타입 헤더 필요)로 받으면 이 테스트가 실패한다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class UserDeletedEventConsumerTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    @Autowired JdbcTemplate jdbc;
    @Autowired KafkaContainer kafka;

    @Test
    @DisplayName("★ 탈퇴 이벤트를 받으면 좋아요는 지우고 행동 기록은 user_id 만 끊는다 — 남의 데이터는 그대로")
    void erasesOnlyTheDeletedUsersData() throws Exception {
        long deleted = newUserId();
        long other = newUserId();
        insertLike(jdbc, deleted, "p-deleted-1");
        insertLike(jdbc, deleted, "p-deleted-2");
        long deletedEventId = insertEvent(jdbc, deleted, "p-deleted-1");
        insertLike(jdbc, other, "p-other-1");
        insertEvent(jdbc, other, "p-other-1");

        publishUserDeleted(kafka.getBootstrapServers(), deleted);

        awaitTrue(() -> likeCount(jdbc, deleted) == 0 && eventCount(jdbc, deleted) == 0, TIMEOUT,
                "탈퇴 회원의 데이터가 정리되지 않았다: userId=" + deleted);
        assertThat(jdbc.queryForObject("select user_id from product_event where id = ?", Long.class, deletedEventId))
                .as("행동 기록은 지우지 않고 사람과의 연결만 끊는다(집계 보존)").isNull();
        assertThat(likeCount(jdbc, other)).isEqualTo(1);
        assertThat(eventCount(jdbc, other)).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 탈퇴가 두 번 와도(최소 1회 발행) 문제없이 처리되고 다음 메시지로 넘어간다")
    void duplicateDeliveryIsHarmless() throws Exception {
        long deleted = newUserId();
        long next = newUserId();
        insertLike(jdbc, deleted, "p-dup-1");
        insertLike(jdbc, next, "p-next-1");

        publishUserDeleted(kafka.getBootstrapServers(), deleted);
        publishUserDeleted(kafka.getBootstrapServers(), deleted);
        publishUserDeleted(kafka.getBootstrapServers(), next);

        awaitTrue(() -> likeCount(jdbc, deleted) == 0 && likeCount(jdbc, next) == 0, TIMEOUT,
                "중복 메시지 뒤의 탈퇴까지 처리되지 않았다");
    }
}
