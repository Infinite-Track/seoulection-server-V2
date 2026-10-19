package com.seoulection.skin.domain.enums;

import java.util.Arrays;
import java.util.Optional;

/**
 * 피부 분석의 10개 표준 지표(AILabTools {@code score_info} 중 다크서클을 제외한 지표). 분석기가 이 중 일부만 줄 수 있다(자체 모델은 모공·주름·색소).
 *
 * <p>각 지표의 {@code key}는 <b>AILabTools score_info 필드명과 동일</b>하다(예: {@code "water_score"}).
 * 상수명은 Java 관례상 대문자라 {@code WATER_SCORE} ↔ {@code "water_score"}처럼 대소문자만 다르다.
 * 원본 11지표를 min으로 접지 않고 1:1로 옮기며 {@code /100}으로 0~1 건강도만 환산한다.
 * {@code label}은 사용자 노출용 라벨(영문).
 *
 * <p>점수는 0.0~1.0 건강도(높을수록 좋음). 동점 정렬·핵심 고민 선정 시 enum 선언 순서를
 * 안정적 tie-breaker로 사용하므로 선언 순서를 임의로 바꾸지 말 것.
 *
 * <p><b>TODO(추천 시스템 도입 시):</b> 현재 선언 순서는 동점 처리를 "결정적"으로 만들기 위한
 * 임시 규칙일 뿐 임상적 우선순위가 아니다. 추천 도메인을 붙일 때 "어떤 고민을 먼저 보여줄지"의
 * 실제 우선순위(가중치/임상 중요도)로 tie-breaker를 교체할 것. (정렬 지점: {@code SkinCategoryReport})
 */
public enum SkinCategory {

    WATER_SCORE("water_score", "Hydration"),
    OILY_INTENSITY_SCORE("oily_intensity_score", "Oiliness"),
    PORES_SCORE("pores_score", "Pores"),
    BLACKHEAD_SCORE("blackhead_score", "Blackheads"),
    ACNE_SCORE("acne_score", "Acne"),
    WRINKLE_SCORE("wrinkle_score", "Wrinkles"),
    SENSITIVITY_SCORE("sensitivity_score", "Sensitivity"),
    MELANIN_SCORE("melanin_score", "Pigmentation"),
    ROUGH_SCORE("rough_score", "Texture"),
    RED_SPOT_SCORE("red_spot_score", "Redness");

    private final String key;
    private final String label;

    SkinCategory(String key, String label) {
        this.key = key;
        this.label = label;
    }

    public String key() {
        return key;
    }

    public String label() {
        return label;
    }

    /** 안정 키("water_score")로 찾는다. 모르는 키면 빈 값 — 설문 전용 지표가 생겨도 응답 조립이 무너지지 않게. */
    public static Optional<SkinCategory> fromKey(String key) {
        return Arrays.stream(values()).filter(c -> c.key.equals(key)).findFirst();
    }

    /** 사용자 노출용 표기. 모르는 키는 키 자체를 돌려준다. */
    public static String labelOf(String key) {
        return fromKey(key).map(SkinCategory::label).orElse(key);
    }
}
