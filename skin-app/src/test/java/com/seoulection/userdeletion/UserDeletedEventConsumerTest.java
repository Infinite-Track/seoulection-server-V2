package com.seoulection.userdeletion;

import com.seoulection.TestcontainersConfiguration;
import com.seoulection.skin.application.port.out.SkinAnalysisRawRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.kafka.KafkaContainer;

import java.time.Duration;

import static com.seoulection.userdeletion.UserDeletedEventTestSupport.answerCount;
import static com.seoulection.userdeletion.UserDeletedEventTestSupport.awaitTrue;
import static com.seoulection.userdeletion.UserDeletedEventTestSupport.feedbackCount;
import static com.seoulection.userdeletion.UserDeletedEventTestSupport.insertAnalysis;
import static com.seoulection.userdeletion.UserDeletedEventTestSupport.insertFeedback;
import static com.seoulection.userdeletion.UserDeletedEventTestSupport.insertSurveyAnswer;
import static com.seoulection.userdeletion.UserDeletedEventTestSupport.newUserId;
import static com.seoulection.userdeletion.UserDeletedEventTestSupport.publishUserDeleted;
import static com.seoulection.userdeletion.UserDeletedEventTestSupport.reportCount;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 회원 탈퇴 이벤트 → 실제 브로커 → 리스너 → Postgres·Mongo. 발행자와 같은 형식(타입 헤더 없는 순수 JSON)으로 보낸다.
 * 분석 원본(Mongo)까지 지워지는지가 핵심이다 — 원본에는 userId 가 없어 리포트를 거쳐야만 찾을 수 있다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class UserDeletedEventConsumerTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    @Autowired JdbcTemplate jdbc;
    @Autowired SkinAnalysisRawRepository raws;
    @Autowired KafkaContainer kafka;

    @Test
    @DisplayName("★ 탈퇴 이벤트를 받으면 리포트·분석 원본·설문 답·피드백을 모두 지운다 — 남의 데이터는 그대로")
    void erasesReportsRawsAndAnswers() throws Exception {
        long deleted = newUserId();
        long other = newUserId();
        String deletedRaw1 = insertAnalysis(jdbc, raws, deleted);
        String deletedRaw2 = insertAnalysis(jdbc, raws, deleted);
        insertSurveyAnswer(jdbc, deleted);
        String otherRaw = insertAnalysis(jdbc, raws, other);
        insertSurveyAnswer(jdbc, other);
        insertFeedback(jdbc, deleted);
        insertFeedback(jdbc, other);

        publishUserDeleted(kafka.getBootstrapServers(), deleted);

        awaitTrue(() -> reportCount(jdbc, deleted) == 0 && answerCount(jdbc, deleted) == 0
                        && feedbackCount(jdbc, deleted) == 0, TIMEOUT,
                "탈퇴 회원의 데이터가 정리되지 않았다: userId=" + deleted);
        assertThat(raws.findById(deletedRaw1)).as("분석 원본(얼굴 분석 결과)도 지워져야 한다").isEmpty();
        assertThat(raws.findById(deletedRaw2)).isEmpty();
        assertThat(reportCount(jdbc, other)).isEqualTo(1);
        assertThat(answerCount(jdbc, other)).isEqualTo(1);
        assertThat(feedbackCount(jdbc, other)).isEqualTo(1);
        assertThat(raws.findById(otherRaw)).isPresent();
    }

    @Test
    @DisplayName("같은 탈퇴가 두 번 와도(최소 1회 발행) 문제없이 처리되고 다음 메시지로 넘어간다")
    void duplicateDeliveryIsHarmless() throws Exception {
        long deleted = newUserId();
        long next = newUserId();
        insertAnalysis(jdbc, raws, deleted);
        insertAnalysis(jdbc, raws, next);

        publishUserDeleted(kafka.getBootstrapServers(), deleted);
        publishUserDeleted(kafka.getBootstrapServers(), deleted);
        publishUserDeleted(kafka.getBootstrapServers(), next);

        awaitTrue(() -> reportCount(jdbc, deleted) == 0 && reportCount(jdbc, next) == 0, TIMEOUT,
                "중복 메시지 뒤의 탈퇴까지 처리되지 않았다");
    }
}
