package com.seoulection.skin.domain.entity;

/** 피부 항목별 설문·사진 병합 신뢰도 정책. 값은 비율이 아니라 정규화 전 신뢰도다. */
public record SkinScorePolicy(
        String featureKey,
        String label,
        double surveyReliability,
        double photoReliability,
        double inconsistentSurveyFactor,
        double badBoundary,
        double goodBoundary,
        String policyVersion
) {
    public SkinScorePolicy {
        validate(surveyReliability, "surveyReliability");
        validate(photoReliability, "photoReliability");
        validate(inconsistentSurveyFactor, "inconsistentSurveyFactor");
        validate(badBoundary, "badBoundary");
        validate(goodBoundary, "goodBoundary");
        if (badBoundary > goodBoundary) {
            throw new IllegalArgumentException("하위 경계는 상위 경계보다 클 수 없습니다.");
        }
        if (surveyReliability + photoReliability <= 0) {
            throw new IllegalArgumentException("설문·사진 신뢰도가 모두 0일 수 없습니다.");
        }
    }

    private static void validate(double value, String name) {
        if (value < 0 || value > 1) throw new IllegalArgumentException(name + "는 0~1이어야 합니다.");
    }
}
