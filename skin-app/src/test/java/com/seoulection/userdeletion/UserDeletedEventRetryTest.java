package com.seoulection.userdeletion;

import com.seoulection.TestcontainersConfiguration;
import com.seoulection.skin.application.port.out.SkinAnalysisRawRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.testcontainers.kafka.KafkaContainer;

import java.time.Duration;
import java.util.List;

import static com.seoulection.userdeletion.UserDeletedEventTestSupport.awaitTrue;
import static com.seoulection.userdeletion.UserDeletedEventTestSupport.insertAnalysis;
import static com.seoulection.userdeletion.UserDeletedEventTestSupport.newUserId;
import static com.seoulection.userdeletion.UserDeletedEventTestSupport.publishUserDeleted;
import static com.seoulection.userdeletion.UserDeletedEventTestSupport.reportCount;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;

/**
 * 🔴 분석 원본(Mongo) 삭제가 실패해도 <b>원본이 고아로 남지 않는다</b> — 실패하면 리포트 삭제도 롤백되어
 * 재시도 때 같은 raw id 를 다시 찾는다.
 *
 * <p>Mongo 삭제를 Postgres 커밋 뒤로 미루면(별도 트랜잭션·AFTER_COMMIT) 리포트가 먼저 사라져 이 테스트가 실패한다.
 * 실패를 {@code ClassCastException} 으로 내는 이유: 기본 오류 처리기는 이 예외를 재시도 없이 건너뛴다 —
 * 계약 팩토리가 그걸 막는지도 함께 본다.
 * (별도 클래스인 이유: {@code @MockitoSpyBean} 이 컨텍스트를 가른다.)
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class UserDeletedEventRetryTest {

    @Autowired JdbcTemplate jdbc;
    @Autowired KafkaContainer kafka;
    @MockitoSpyBean SkinAnalysisRawRepository raws;

    @Test
    @DisplayName("★ 원본 삭제가 한 번 실패해도 재시도되어 리포트·원본이 모두 지워진다")
    void failedRawDeletionIsRetriedWithoutOrphans() throws Exception {
        long deleted = newUserId();
        String rawId = insertAnalysis(jdbc, raws, deleted);
        doThrow(new ClassCastException("Mongo 일시 장애 흉내"))
                .doCallRealMethod()
                .when(raws).deleteAllById(List.of(rawId));

        publishUserDeleted(kafka.getBootstrapServers(), deleted);

        awaitTrue(() -> reportCount(jdbc, deleted) == 0 && raws.findById(rawId).isEmpty(), Duration.ofSeconds(30),
                "재시도 뒤에도 정리되지 않았다(원본 고아 또는 건너뜀): userId=" + deleted);
        assertThat(raws.findById(rawId)).isEmpty();
    }
}
