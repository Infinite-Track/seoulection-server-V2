package com.seoulection.survey.infrastructure;

import com.seoulection.survey.domain.enums.SurveyQuestionKey;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 설문 문항·선택지 마스터의 <b>초기 시드</b>. 옛 {@code AvoidanceFlag}/{@code SkinConcern} enum 상수를
 * 그대로 행으로 옮긴다 — {@code code == 옛 enum 상수명}이라 <b>이미 저장된 jsonb 응답과 100% 호환</b>된다.
 *
 * <p><b>왜 앱 기동 시점인가:</b> 이 저장소엔 Flyway가 없고 스키마는 {@code ddl-auto=update}로 만들어진다.
 * {@code postgres-init/}는 <b>볼륨이 비어 있을 때 한 번만</b> 실행되므로 기존 로컬 DB와 Testcontainers(매번 새 컨테이너,
 * init 마운트 없음) 양쪽을 커버하지 못한다. 기동 시 멱등 시드가 세 경우를 모두 덮는 유일한 방법이다.
 *
 * <p>⚠️ <b>절대 덮어쓰지 않는다</b>({@code ON CONFLICT DO NOTHING}). 관리자가 어드민에서 고친 문구·순서·활성 여부를
 * 재기동 때마다 되돌려버리면 CRUD 자체가 무의미해진다. 없는 행만 채운다.
 */
@Component
@RequiredArgsConstructor
public class SurveyMasterDataSeeder implements ApplicationRunner {

    /** {@code (questionKey, code, label, sortOrder, exclusive)} — 옛 enum의 선언 순서가 sortOrder가 된다. */
    private record SeedOption(SurveyQuestionKey questionKey, String code, String label,
                              int sortOrder, boolean exclusive) {
    }

    private static final List<SeedOption> SEED_OPTIONS = List.of(
            new SeedOption(SurveyQuestionKey.AVOIDANCE, "PREGNANT",
                    "I am currently pregnant.", 1, false),
            new SeedOption(SurveyQuestionKey.AVOIDANCE, "BREASTFEEDING",
                    "I am currently breastfeeding.", 2, false),
            new SeedOption(SurveyQuestionKey.AVOIDANCE, "FRAGRANCE_ALLERGY",
                    "I have a fragrance allergy or prefer fragrance-free products.", 3, false),
            new SeedOption(SurveyQuestionKey.AVOIDANCE, "ALCOHOL_SENSITIVE",
                    "My skin is sensitive to alcohol-based skincare products, or I prefer to avoid them.", 4, false),
            // 옛 AvoidanceFlag.NONE의 "단독 선택" 규칙이 하드코딩에서 이 컬럼으로 옮겨왔다.
            new SeedOption(SurveyQuestionKey.AVOIDANCE, "NONE",
                    "None of the above.", 5, true),
            new SeedOption(SurveyQuestionKey.CONCERN, "ACNE", "Acne", 1, false),
            new SeedOption(SurveyQuestionKey.CONCERN, "PORES", "Pores", 2, false));

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        jdbcTemplate.update("""
                insert into survey_question (question_key, title, sort_order) values
                    ('AVOIDANCE', 'Any of these apply to you?', 1),
                    ('CONCERN', 'What''s your main skin concern lately?', 2)
                on conflict (question_key) do nothing""");

        SEED_OPTIONS.forEach(o -> jdbcTemplate.update("""
                        insert into survey_option (question_key, code, label, sort_order, exclusive, active)
                        values (?, ?, ?, ?, ?, true)
                        on conflict (question_key, code) do nothing""",
                o.questionKey().name(), o.code(), o.label(), o.sortOrder(), o.exclusive()));
    }
}
