package com.seoulection.survey.infrastructure;

import com.seoulection.TestcontainersConfiguration;
import com.seoulection.survey.domain.entity.SurveyAnswer;
import com.seoulection.survey.domain.repository.SurveyAnswerRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 설문 답 저장소 어댑터({@code SurveyAnswerRepositoryImpl}) 검증 — 도메인 포트로 주입받아 왕복을 확인한다.
 * SeoulectionApplicationTests와 동일 컨텍스트 설정이라 Testcontainers 컨테이너를 캐시 공유한다.
 *
 * <p>핵심: jsonb 컬럼({@code codes})이 Jackson 3로 라운드트립되어 코드 목록과 <b>순서</b>까지 그대로
 * 복원되는지, 그리고 <b>문항 단위 upsert</b>인지 — 옛 {@code SurveyResponse}(사용자당 1행 통째 교체)와 달리
 * 이번 호출에 포함되지 않은 다른 문항의 답은 그대로 남아야 한다.
 *
 * <p>여기서는 저장소만 본다 — 코드 유효성 검증은 카탈로그의 몫이라 이 계층을 통과하지 않는다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class SurveyAnswerRepositoryIT {

    @Autowired
    SurveyAnswerRepository repository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("설문 답을 저장하면 jsonb 코드 목록이 순서까지 그대로 재현된다")
    void saveAndFind_roundTripsJsonbCodes() {
        Instant answeredAt = Instant.parse("2026-07-17T04:20:00Z");

        List<SurveyAnswer> saved = repository.saveAll(101L, List.of(
                SurveyAnswer.of("AVOIDANCE", List.of("PREGNANT", "FRAGRANCE_ALLERGY"), answeredAt),
                SurveyAnswer.of("WATER_DIRECT", List.of("WATER_VERY_DRY"), answeredAt)));

        assertEquals(2, saved.size());

        Map<String, SurveyAnswer> byQuestion = repository.findByUserId(101L).stream()
                .collect(Collectors.toMap(SurveyAnswer::questionKey, a -> a));

        assertEquals(List.of("PREGNANT", "FRAGRANCE_ALLERGY"), byQuestion.get("AVOIDANCE").codes());
        assertEquals(List.of("WATER_VERY_DRY"), byQuestion.get("WATER_DIRECT").codes());
        assertEquals(answeredAt, byQuestion.get("AVOIDANCE").answeredAt());
    }

    @Test
    @DisplayName("중복 코드는 순서를 유지한 채 한 번만 남는다")
    void save_duplicateCodes_dedupedKeepingOrder() {
        List<SurveyAnswer> saved = repository.saveAll(303L, List.of(
                SurveyAnswer.of("AVOIDANCE", List.of("PREGNANT", "FRAGRANCE_ALLERGY", "PREGNANT"),
                        Instant.parse("2026-07-17T02:00:00Z"))));

        assertEquals(List.of("PREGNANT", "FRAGRANCE_ALLERGY"), saved.get(0).codes());
    }

    @Test
    @DisplayName("★ 문항 단위 upsert — 재제출한 문항만 교체되고, 이번에 포함되지 않은 다른 문항의 답은 그대로 남는다")
    void resubmit_replacesOnlyThatQuestion_othersUntouched() {
        repository.saveAll(202L, List.of(
                SurveyAnswer.of("AVOIDANCE", List.of("PREGNANT"), Instant.parse("2026-07-17T00:00:00Z")),
                SurveyAnswer.of("WATER_DIRECT", List.of("WATER_VERY_DRY"), Instant.parse("2026-07-17T00:00:00Z"))));

        // AVOIDANCE만 다시 제출 — WATER_DIRECT는 이번 호출에 없다.
        repository.saveAll(202L, List.of(
                SurveyAnswer.of("AVOIDANCE", List.of("NONE"), Instant.parse("2026-07-17T01:00:00Z"))));

        Map<String, SurveyAnswer> byQuestion = repository.findByUserId(202L).stream()
                .collect(Collectors.toMap(SurveyAnswer::questionKey, a -> a));

        assertEquals(List.of("NONE"), byQuestion.get("AVOIDANCE").codes());
        // WATER_DIRECT는 두 번째 saveAll에 안 실렸으니 첫 제출 값 그대로다.
        assertEquals(List.of("WATER_VERY_DRY"), byQuestion.get("WATER_DIRECT").codes());

        Long rows = jdbcTemplate.queryForObject(
                "select count(*) from survey_answer where user_id = 202", Long.class);
        assertEquals(2L, rows);
    }

    @Test
    @DisplayName("같은 문항을 재제출하면 행이 늘지 않고 교체된다(문항당 최신 답 1개)")
    void resubmit_sameQuestion_replacesInPlace_singleRow() {
        repository.saveAll(404L, List.of(
                SurveyAnswer.of("WATER_DIRECT", List.of("WATER_VERY_DRY"), Instant.parse("2026-07-17T00:00:00Z"))));
        repository.saveAll(404L, List.of(
                SurveyAnswer.of("WATER_DIRECT", List.of("WATER_WELL_HYDRATED"), Instant.parse("2026-07-17T01:00:00Z"))));

        List<SurveyAnswer> found = repository.findByUserId(404L);
        assertEquals(1, found.size());
        assertEquals(List.of("WATER_WELL_HYDRATED"), found.get(0).codes());
    }

    @Test
    @DisplayName("제출한 적 없는 사용자 조회는 빈 목록")
    void findByUserId_absent_returnsEmpty() {
        assertTrue(repository.findByUserId(999999L).isEmpty());
    }
}
