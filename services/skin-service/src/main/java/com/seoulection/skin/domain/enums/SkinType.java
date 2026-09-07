package com.seoulection.skin.domain.enums;

/**
 * 피부 타입.
 * <p>{@code displayName}은 사용자에게 노출되는 표기(영문), {@code code}는 프론트/추천 도메인 매칭용
 * 안정적 머신 코드. 표기는 바뀔 수 있어도(언어 전환 포함) code는 계약으로 고정한다.
 */
public enum SkinType {

    DRY("Dry", "dry"),
    OILY("Oily", "oily"),
    COMBINATION("Combination", "combination"),
    NORMAL("Normal", "normal"),
    SENSITIVE("Sensitive", "sensitive");

    private final String displayName;
    private final String code;

    SkinType(String displayName, String code) {
        this.displayName = displayName;
        this.code = code;
    }

    public String displayName() {
        return displayName;
    }

    public String code() {
        return code;
    }
}
