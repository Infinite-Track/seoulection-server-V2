package com.seoulection.survey.domain.enums;

/**
 * 사용자가 회피하고 싶은 성분/상태(설문 Q1).
 *
 * <p>{@code displayName()}은 설문 화면에 노출되는 영문 카피(문자열 하드코딩 금지, {@code java.md}).
 *
 * <p><b>⚠️ 선언 순서 = jsonb 저장/응답 배열 순서(결정성 계약).</b> 그리고 <b>상수명이 곧 저장·API 계약 키</b>다
 * (추천 도메인이 읽을 안정 키). 순서를 바꾸거나 상수명을 고치면 저장된 데이터·프론트 계약이 함께 깨진다 → <b>변경 금지</b>.
 * 확장은 <b>맨 끝에 추가</b>만 허용.
 */
public enum AvoidanceFlag {

    PREGNANT("I am currently pregnant."),
    BREASTFEEDING("I am currently breastfeeding."),
    FRAGRANCE_ALLERGY("I have a fragrance allergy or prefer fragrance-free products."),
    ALCOHOL_SENSITIVE("My skin is sensitive to alcohol-based skincare products, or I prefer to avoid them."),
    NONE("None of the above.");

    private final String displayName;

    AvoidanceFlag(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
