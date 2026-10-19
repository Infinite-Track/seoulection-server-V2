package com.seoulection.skin.application.service;

import com.seoulection.skin.application.port.out.SkinScorePolicyRepository;
import com.seoulection.skin.domain.entity.SkinScorePolicy;
import com.seoulection.skin.domain.vo.CategoryScore;
import com.seoulection.survey.application.dto.result.SurveyDerivedInput;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class SkinScoreCombinerTest {
    @Mock SkinScorePolicyRepository policyRepository;
    @InjectMocks SkinScoreCombiner combiner;

    @Test
    void coreFeatureUsesSurveyOnly() {
        // 저장된 신뢰도 값과 무관하게 CORE의 원천은 설문으로 고정된다.
        given(policyRepository.findAll()).willReturn(List.of(policy("water_score", 0.33, 1.0)));
        var survey = new SurveyDerivedInput(List.of(),
                List.of(new CategoryScore("water_score", 0.1)), null, Set.of("water_score"));

        var result = combiner.combine(List.of(new CategoryScore("water_score", 0.9)), survey);

        assertThat(result.get(0).score()).isEqualTo(0.1);
        assertThat(result.get(0).level()).isEqualTo("bad");
    }

    @Test
    @DisplayName("★ 설문이 없는 CORE 지표는 사진 값으로 대신하지 않고 결과에서 뺀다 — 분석기에 따라 결과가 달라지지 않게")
    void coreFeatureWithoutSurveyIsDropped() {
        given(policyRepository.findAll()).willReturn(List.of(
                policy("water_score", 0.33, 1.0), policy("pores_score", 0.74, 0.89)));
        var photo = List.of(new CategoryScore("water_score", 0.9), new CategoryScore("pores_score", 0.5));

        var result = combiner.combine(photo, SurveyDerivedInput.of(List.of(), List.of()));

        assertThat(result).extracting(CategoryScore::key).containsExactly("pores_score");
    }

    @Test
    void photoFeatureUsesPhotoOnlyAndPhotoDistributionBoundary() {
        // 저장된 신뢰도 값과 무관하게 비 CORE의 원천은 사진으로 고정된다.
        given(policyRepository.findAll()).willReturn(List.of(policy("pores_score", 0.74, 0.89)));
        var survey = new SurveyDerivedInput(List.of(),
                List.of(new CategoryScore("pores_score", 0.1)), null, Set.of());

        var result = combiner.combine(List.of(new CategoryScore("pores_score", 0.9)), survey);

        assertThat(result.get(0).score()).isEqualTo(0.9);
        assertThat(result.get(0).level()).isEqualTo("good");
    }

    @Test
    void missingSurveyClassifiesPhotoWithDistributionBoundary() {
        given(policyRepository.findAll()).willReturn(List.of(policy("acne_score", 0.95, 1.0)));
        var photo = new CategoryScore("acne_score", 0.7);

        assertThat(combiner.combine(List.of(photo), SurveyDerivedInput.of(List.of(), List.of())))
                .containsExactly(new CategoryScore("acne_score", 0.7, "bad"));
    }

    @Test
    @DisplayName("사진 분석기가 주지 않은 지표(자체 모델의 블랙헤드 등)는 설문값으로 채운다")
    void photoMissingFeatureIsFilledFromSurvey() {
        given(policyRepository.findAll()).willReturn(List.of(policy("blackhead_score", 0.3, 0.7)));
        var survey = new SurveyDerivedInput(List.of(),
                List.of(new CategoryScore("blackhead_score", 0.5)), null, Set.of());

        var result = combiner.combine(List.of(new CategoryScore("pores_score", 0.9)), survey);

        assertThat(result).containsExactly(
                new CategoryScore("pores_score", 0.9),
                new CategoryScore("blackhead_score", 0.5, "okay"));
    }

    private SkinScorePolicy policy(String key, double badBoundary, double goodBoundary) {
        return new SkinScorePolicy(key, key, 0.0, 1.0, 0.7, badBoundary, goodBoundary, "skin-score-v1");
    }
}
