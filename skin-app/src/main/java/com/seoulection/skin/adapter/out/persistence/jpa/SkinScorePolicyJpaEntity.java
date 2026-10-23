package com.seoulection.skin.adapter.out.persistence.jpa;

import com.seoulection.skin.domain.entity.SkinScorePolicy;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "skin_score_policy")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SkinScorePolicyJpaEntity {
    @Id
    @Column(name = "feature_key", length = 64)
    private String featureKey;
    @Column(nullable = false, length = 64)
    private String label;
    @Column(name = "survey_reliability", nullable = false)
    private double surveyReliability;
    @Column(name = "photo_reliability", nullable = false)
    private double photoReliability;
    @Column(name = "inconsistent_survey_factor", nullable = false)
    private double inconsistentSurveyFactor;
    @Column(name = "bad_boundary", nullable = false)
    private double badBoundary;
    @Column(name = "good_boundary", nullable = false)
    private double goodBoundary;
    @Column(name = "policy_version", nullable = false, length = 32)
    private String policyVersion;
    /** 설문 리졸버가 이 지표를 계산하려면 답한 SCORE 비중이 전체의 몇 이상이어야 하나. V11에서 추가. */
    @Column(name = "min_answered_weight", nullable = false, columnDefinition = "float(53) default 0.5")
    private double minAnsweredWeight;

    /** 설문 점수용 경계(V19). null 이면 사진 경계를 쓴다. */
    @Column(name = "survey_bad_boundary")
    private Double surveyBadBoundary;

    @Column(name = "survey_good_boundary")
    private Double surveyGoodBoundary;

    SkinScorePolicy toDomain() {
        return new SkinScorePolicy(featureKey, label, surveyReliability, photoReliability,
                inconsistentSurveyFactor, badBoundary, goodBoundary, policyVersion, minAnsweredWeight,
                surveyBadBoundary, surveyGoodBoundary);
    }
}
