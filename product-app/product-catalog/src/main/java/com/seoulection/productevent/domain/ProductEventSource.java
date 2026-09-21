package com.seoulection.productevent.domain;

import com.fasterxml.jackson.annotation.JsonCreator;

import java.util.Locale;

public enum ProductEventSource {
    HOME,
    SEARCH,
    CATEGORY,
    CURATION,
    RECOMMENDATION,
    LIKED_PRODUCTS,
    PRODUCT_DETAIL;

    /**
     * 요청 본문의 값을 <b>대소문자·앞뒤 공백 무시</b>로 읽는다.
     *
     * <p>🔴 이게 없으면 <b>큐레이션 화면의 하트가 조용히 깨진다.</b> 프론트는 이 값을 소문자로 보내는데
     * ({@code {"source":"recommendation"}}), Jackson 의 기본 enum 파싱은 대소문자를 구분해 본문 전체가
     * 400(INVALID_INPUT)으로 떨어진다. 목록·상세의 하트는 본문 없이 호출해서 멀쩡하기 때문에
     * "일부 화면에서만 좋아요가 안 된다"로 나타나 원인을 찾기 어렵다(2026-09-22 실측 — V1·V2 양쪽 모두 그랬다).
     *
     * <p>⚠️ 모르는 값을 null 로 삼키지 않는다 — 오타가 조용히 "출처 없음"으로 저장되면 행동 로그가
     * 말없이 비어 간다. 값이 아예 없는 것(null·빈 문자열)만 "안 보냈다"로 다룬다.
     */
    @JsonCreator
    public static ProductEventSource from(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        for (ProductEventSource source : values()) {
            if (source.name().equals(normalized)) {
                return source;
            }
        }
        throw new IllegalArgumentException("Unknown product event source: " + value);
    }
}
