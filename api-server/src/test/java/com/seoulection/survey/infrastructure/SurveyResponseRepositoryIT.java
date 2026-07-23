package com.seoulection.survey.infrastructure;

import com.seoulection.TestcontainersConfiguration;
import com.seoulection.survey.domain.entity.SurveyResponse;
import com.seoulection.survey.domain.repository.SurveyResponseRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 설문 응답 저장소 어댑터({@code SurveyResponseRepositoryImpl}) 검증 — 도메인 포트로 주입받아 왕복을 확인한다.
 * SeoulectionApplicationTests와 동일 컨텍스트 설정이라 Testcontainers 컨테이너를 캐시 공유한다.
 *
 * <p>핵심: jsonb 컬럼(avoidances/concerns)이 Jackson 3로 라운드트립되어 코드 목록과 <b>순서</b>까지 그대로
 * 복원되는지, 그리고 자연 PK(userId)라 재제출이 새 행을 만들지 않고 <b>교체</b>되는지(사용자당 1행).
 *
 * <p>여기서는 저장소만 본다 — 코드 유효성 검증은 카탈로그의 몫이라 이 계층을 통과하지 않는다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class SurveyResponseRepositoryIT {

    @Autowired
    SurveyResponseRepository repository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("설문을 저장하면 jsonb 회피·고민 코드 목록이 순서까지 그대로 재현된다")
    void saveAndFind_roundTripsJsonbCodes() {
        SurveyResponse saved = repository.save(SurveyResponse.of(
                101L,
                List.of("PREGNANT", "FRAGRANCE_ALLERGY"),
                List.of("ACNE", "PORES"),
                Instant.parse("2026-07-17T04:20:00Z")));

        assertEquals(List.of("PREGNANT", "FRAGRANCE_ALLERGY"), saved.avoidances());

        SurveyResponse found = repository.findByUserId(101L).orElseThrow();
        assertEquals(List.of("PREGNANT", "FRAGRANCE_ALLERGY"), found.avoidances());
        assertEquals(List.of("ACNE", "PORES"), found.concerns());
        assertEquals(Instant.parse("2026-07-17T04:20:00Z"), found.submittedAt());
    }

    @Test
    @DisplayName("중복 코드는 순서를 유지한 채 한 번만 남는다")
    void save_duplicateCodes_dedupedKeepingOrder() {
        SurveyResponse saved = repository.save(SurveyResponse.of(303L,
                List.of("PREGNANT", "FRAGRANCE_ALLERGY", "PREGNANT"), List.of(),
                Instant.parse("2026-07-17T02:00:00Z")));

        assertEquals(List.of("PREGNANT", "FRAGRANCE_ALLERGY"), saved.avoidances());
    }

    @Test
    @DisplayName("같은 userId로 두 번 제출하면 이전 응답을 교체하고 행은 1개만 남는다(자연 PK upsert)")
    void resubmit_replacesInPlace_singleRow() {
        repository.save(SurveyResponse.of(202L,
                List.of("PREGNANT"), List.of("ACNE"),
                Instant.parse("2026-07-17T00:00:00Z")));
        repository.save(SurveyResponse.of(202L,
                List.of("NONE"), List.of(),
                Instant.parse("2026-07-17T01:00:00Z")));

        SurveyResponse found = repository.findByUserId(202L).orElseThrow();
        // 첫 제출 값은 0개 잔존 — 두 번째 값으로 덮였다.
        assertEquals(List.of("NONE"), found.avoidances());
        assertTrue(found.concerns().isEmpty());

        Long rows = jdbcTemplate.queryForObject(
                "select count(*) from survey_response where user_id = 202", Long.class);
        assertEquals(1L, rows);
    }

    @Test
    @DisplayName("제출한 적 없는 사용자 조회는 Optional.empty")
    void findByUserId_absent_returnsEmpty() {
        assertTrue(repository.findByUserId(999999L).isEmpty());
    }
}
