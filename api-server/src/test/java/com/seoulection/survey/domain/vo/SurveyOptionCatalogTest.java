package com.seoulection.survey.domain.vo;

import com.seoulection.survey.domain.entity.SurveyOption;
import com.seoulection.survey.domain.enums.SurveyQuestionKey;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 선택지 검증·정규화 규칙 — 스프링 없이 도는 순수 도메인 테스트.
 *
 * <p>선택지가 enum이던 시절 {@code EnumSet}이 공짜로 주던 보증(모르는 값 차단·중복 제거·결정적 순서)을
 * 카탈로그가 실제로 대신하고 있는지가 관심사다. 이게 깨지면 컨트롤러 테스트가 아니라 여기서 먼저 걸려야 한다.
 */
class SurveyOptionCatalogTest {

    private static SurveyOption option(String code, int sortOrder, boolean exclusive, boolean active) {
        return new SurveyOption(null, SurveyQuestionKey.AVOIDANCE, code, code + " label",
                sortOrder, exclusive, active);
    }

    private static final SurveyOptionCatalog CATALOG = SurveyOptionCatalog.of(
            SurveyQuestionKey.AVOIDANCE,
            List.of(option("PREGNANT", 1, false, true),
                    option("FRAGRANCE_ALLERGY", 3, false, true),
                    option("RETIRED", 4, false, false),
                    option("NONE", 5, true, true)));

    @Test
    @DisplayName("뒤섞어 넣어도 sortOrder 순으로 정렬된다 — 옛 enum 선언 순서를 대체하는 결정성")
    void normalize_sortsBySortOrder() {
        assertEquals(List.of("PREGNANT", "FRAGRANCE_ALLERGY"),
                CATALOG.normalize(List.of("FRAGRANCE_ALLERGY", "PREGNANT")));
    }

    @Test
    @DisplayName("중복은 제거된다")
    void normalize_removesDuplicates() {
        assertEquals(List.of("PREGNANT"), CATALOG.normalize(List.of("PREGNANT", "PREGNANT")));
    }

    @Test
    @DisplayName("빈 목록은 그대로 허용된다(미선택은 오류가 아니다)")
    void normalize_emptyAllowed() {
        assertTrue(CATALOG.normalize(List.of()).isEmpty());
    }

    @Test
    @DisplayName("모르는 코드는 거부된다")
    void normalize_unknownCode_throws() {
        assertThrows(IllegalArgumentException.class, () -> CATALOG.normalize(List.of("FOO")));
    }

    @Test
    @DisplayName("★ 비활성 코드는 '모르는 코드'와 똑같이 거부된다 — 관리자의 soft delete가 실효를 갖는 지점")
    void normalize_inactiveCode_throws() {
        assertThrows(IllegalArgumentException.class, () -> CATALOG.normalize(List.of("RETIRED")));
    }

    @Test
    @DisplayName("단독 선택 항목을 다른 항목과 함께 고르면 거부된다 (옛 NONE 규칙)")
    void normalize_exclusiveWithOthers_throws() {
        assertThrows(IllegalArgumentException.class,
                () -> CATALOG.normalize(List.of("NONE", "PREGNANT")));
    }

    @Test
    @DisplayName("단독 선택 항목을 혼자 고르는 건 허용된다")
    void normalize_exclusiveAlone_allowed() {
        assertEquals(List.of("NONE"), CATALOG.normalize(List.of("NONE")));
    }

    @Test
    @DisplayName("활성 선택지 목록에서 비활성은 빠지고 순서는 유지된다")
    void activeOptions_excludesInactive() {
        assertEquals(List.of("PREGNANT", "FRAGRANCE_ALLERGY", "NONE"),
                CATALOG.activeOptions().stream().map(SurveyOption::code).toList());
    }

    @Test
    @DisplayName("sortOrder가 같으면 code 사전순으로 동점을 깬다 — 관리자가 순서를 중복 입력해도 흔들리지 않는다")
    void normalize_tieBrokenByCode() {
        SurveyOptionCatalog tied = SurveyOptionCatalog.of(SurveyQuestionKey.AVOIDANCE,
                List.of(option("B_CODE", 1, false, true), option("A_CODE", 1, false, true)));

        assertEquals(List.of("A_CODE", "B_CODE"), tied.normalize(List.of("B_CODE", "A_CODE")));
    }
}
