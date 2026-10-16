package com.seoulection.userdeletion;

import com.seoulection.TestcontainersConfiguration;
import com.seoulection.userdeletion.application.service.UserDataErasureService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.kafka.KafkaContainer;

import java.time.Duration;

import static com.seoulection.userdeletion.UserDeletedEventTestSupport.awaitTrue;
import static com.seoulection.userdeletion.UserDeletedEventTestSupport.insertLike;
import static com.seoulection.userdeletion.UserDeletedEventTestSupport.likeCount;
import static com.seoulection.userdeletion.UserDeletedEventTestSupport.newUserId;
import static com.seoulection.userdeletion.UserDeletedEventTestSupport.publishUserDeleted;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/**
 * 🔴 처리에 실패한 탈퇴는 <b>건너뛰지 않고</b> 다시 시도된다 — 건너뛰면 개인정보가 영영 남는다.
 *
 * <p>일부러 {@code ClassCastException} 으로 실패시킨다. Spring Kafka 의 기본 오류 처리기는 이 예외를 "재시도 불가"로 보고
 * <b>로그만 남기고 건너뛴다</b> — 계약 팩토리가 분류를 비워 두지 않았다면 이 테스트가 실패한다.
 * (별도 클래스인 이유: {@code @MockitoSpyBean} 이 컨텍스트를 갈라서 같은 클래스에 두면 다른 테스트까지 가짜를 쓴다.)
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class UserDeletedEventRetryTest {

    @Autowired JdbcTemplate jdbc;
    @Autowired KafkaContainer kafka;
    @MockitoSpyBean UserDataErasureService userDataErasureService;

    @Test
    @DisplayName("★ 첫 처리가 실패해도 재시도되어 결국 정리된다")
    void failedErasureIsRetriedNotSkipped() throws Exception {
        long deleted = newUserId();
        insertLike(jdbc, deleted, "p-retry-1");
        doThrow(new ClassCastException("일시 장애 흉내"))
                .doCallRealMethod()
                .when(userDataErasureService).eraseUserData(deleted);

        publishUserDeleted(kafka.getBootstrapServers(), deleted);

        awaitTrue(() -> likeCount(jdbc, deleted) == 0, Duration.ofSeconds(30),
                "실패한 탈퇴가 재시도되지 않았다(건너뛰었다): userId=" + deleted);
        verify(userDataErasureService, atLeast(2)).eraseUserData(eq(deleted));
    }
}
