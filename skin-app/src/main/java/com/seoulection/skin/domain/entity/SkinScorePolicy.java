package com.seoulection.skin.domain.entity;

/**
 * 피부 항목별 점수 정책 — 지표 10개의 <b>마스터</b>이기도 하다({@code survey_question.feature_key}가 이 테이블을 참조).
 *
 * <p>{@code surveyReliability}·{@code photoReliability}·{@code inconsistentSurveyFactor}는 저장은 되지만
 * 현재 {@code SkinScoreCombiner}는 읽지 않는다(원천을 항목별로 코드에 고정). 실제로 쓰이는 값은
 * {@code badBoundary}·{@code goodBoundary}(등급 경계)와 {@code minAnsweredWeight}(설문 리졸버)다.
 *
 * @param minAnsweredWeight 답한 SCORE 문항의 비중 합이 전체 SCORE 비중의 이 비율 미만이면 그 지표는 계산하지 않는다.
 *                          예: 민감 5문항(각 20%)에 0.8 → 4문항 이상 답해야 점수가 나온다. 0.5면 두 문항 중 하나만
 *                          답해도 계산된다(옛 동작).
 */
public record SkinScorePolicy(
        String featureKey,
        String label,
        double surveyReliability,
        double photoReliability,
        double inconsistentSurveyFactor,
        double badBoundary,
        double goodBoundary,
        String policyVersion,
        double minAnsweredWeight
) {
    public SkinScorePolicy {
        validate(surveyReliability, "surveyReliability");
        validate(photoReliability, "photoReliability");
        validate(inconsistentSurveyFactor, "inconsistentSurveyFactor");
        validate(badBoundary, "badBoundary");
        validate(goodBoundary, "goodBoundary");
        validate(minAnsweredWeight, "minAnsweredWeight");
        if (badBoundary > goodBoundary) {
            throw new IllegalArgumentException("하위 경계는 상위 경계보다 클 수 없습니다.");
        }
        if (surveyReliability + photoReliability <= 0) {
            throw new IllegalArgumentException("설문·사진 신뢰도가 모두 0일 수 없습니다.");
        }
    }

    /** 옛 호출부 호환 — {@code minAnsweredWeight}는 V11 기본값 0.5. */
    public SkinScorePolicy(String featureKey, String label, double surveyReliability, double photoReliability,
                           double inconsistentSurveyFactor, double badBoundary, double goodBoundary,
                           String policyVersion) {
        this(featureKey, label, surveyReliability, photoReliability, inconsistentSurveyFactor,
                badBoundary, goodBoundary, policyVersion, 0.5);
    }

    private static void validate(double value, String name) {
        if (value < 0 || value > 1) throw new IllegalArgumentException(name + "는 0~1이어야 합니다.");
    }
}
