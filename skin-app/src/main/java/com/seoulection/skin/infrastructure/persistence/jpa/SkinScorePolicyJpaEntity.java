package com.seoulection.skin.infrastructure.persistence.jpa;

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

    SkinScorePolicy toDomain() {
        return new SkinScorePolicy(featureKey, label, surveyReliability, photoReliability,
                inconsistentSurveyFactor, badBoundary, goodBoundary, policyVersion);
    }
}
