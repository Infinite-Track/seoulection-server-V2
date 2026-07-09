package com.seoulection.skin.domain.enums;

/**
 * 피부 타입.
 * <p>{@code displayName}은 사용자에게 노출되는 한글 표기, {@code code}는 프론트/추천 도메인 매칭용
 * 안정적 머신 코드(영문). 한글 표기는 바뀔 수 있어도 code는 계약으로 고정한다.
 */
public enum SkinType {

    DRY("건성", "dry"),
    OILY("지성", "oily"),
    COMBINATION("복합성", "combination"),
    NORMAL("중성", "normal"),
    SENSITIVE("민감성", "sensitive");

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
