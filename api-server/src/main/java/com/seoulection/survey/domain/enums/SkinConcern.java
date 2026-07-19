package com.seoulection.survey.domain.enums;

/**
 * 사용자가 신경 쓰는 피부 고민(설문 Q2).
 *
 * <p>{@code displayName()}은 설문 화면에 노출되는 영문 카피. <b>선언 순서 = jsonb 저장/응답 배열 순서</b>,
 * <b>상수명 = 저장·API 계약 키</b>(추천 도메인이 읽을 안정 키) → <b>변경 금지</b>. 확장은 맨 끝에 추가만.
 */
public enum SkinConcern {

    ACNE("Acne"),
    PORES("Pores");

    private final String displayName;

    SkinConcern(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
