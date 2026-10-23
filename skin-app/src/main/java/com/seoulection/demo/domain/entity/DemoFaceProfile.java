package com.seoulection.demo.domain.entity;

import java.util.Comparator;
import java.util.Map;
import java.util.Optional;

/**
 * 데모 얼굴 — /start 진입 흐름에서 사진을 찍기 전에 고르는 "비슷한 상태의 얼굴"(통합본 V2.4 · V20).
 *
 * @param scores 지표 키(skin_score_policy) → 점수(0~1, 높을수록 좋음). 어드민이 정한 예시값이지 분석 결과가 아니다.
 */
public record DemoFaceProfile(String code, String label, String imageUrl, int sortOrder, boolean active,
                              Map<String, Double> scores) {

    /** 지표가 빠져 있으면 이 값으로 본다(Good 경계). */
    public static final double DEFAULT_SCORE = 0.75;

    /** 이 얼굴의 대표 고민 — 점수가 가장 낮은 지표. 점수가 없으면 비어 있다. */
    public Optional<String> primaryConcern() {
        return scores.entrySet().stream()
                .min(Comparator.comparingDouble(Map.Entry<String, Double>::getValue).thenComparing(Map.Entry::getKey))
                .map(Map.Entry::getKey);
    }

    public double scoreOf(String featureKey) {
        return scores.getOrDefault(featureKey, DEFAULT_SCORE);
    }
}
