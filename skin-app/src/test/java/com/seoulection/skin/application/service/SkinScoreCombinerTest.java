package com.seoulection.skin.application.service;

import com.seoulection.skin.domain.entity.SkinScorePolicy;
import com.seoulection.skin.application.port.out.SkinScorePolicyRepository;
import com.seoulection.skin.domain.vo.CategoryScore;
import com.seoulection.survey.application.dto.result.SurveyDerivedInput;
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
        given(policyRepository.findAll()).willReturn(List.of(policy("water_score", 0.0, 1.0,
                0.33, 1.0)));
        var survey = new SurveyDerivedInput(List.of(),
                List.of(new CategoryScore("water_score", "Hydration", 0.1)), null,
                Set.of("water_score"));

        var result = combiner.combine(
                List.of(new CategoryScore("water_score", "Hydration", 0.9)), survey);

        assertThat(result.get(0).score()).isEqualTo(0.1);
        assertThat(result.get(0).level()).isEqualTo("bad");
    }

    @Test
    void photoFeatureUsesPhotoOnlyAndPhotoDistributionBoundary() {
        // 저장된 신뢰도 값과 무관하게 비 CORE의 원천은 사진으로 고정된다.
        given(policyRepository.findAll()).willReturn(List.of(policy("pores_score", 1.0, 0.0,
                0.74, 0.89)));
        var survey = new SurveyDerivedInput(List.of(),
                List.of(new CategoryScore("pores_score", "Pores", 0.1)), null, Set.of());

        var result = combiner.combine(
                List.of(new CategoryScore("pores_score", "Pores", 0.9)), survey);

        assertThat(result.get(0).score()).isEqualTo(0.9);
        assertThat(result.get(0).level()).isEqualTo("good");
    }

    @Test
    void missingSurveyClassifiesPhotoWithDistributionBoundary() {
        given(policyRepository.findAll()).willReturn(List.of(policy("acne_score", 0.0, 1.0,
                0.95, 1.0)));
        var photo = new CategoryScore("acne_score", "Acne", 0.7);

        assertThat(combiner.combine(List.of(photo), SurveyDerivedInput.of(List.of(), List.of())))
                .containsExactly(new CategoryScore("acne_score", "Acne", 0.7, "bad"));
    }

    private SkinScorePolicy policy(String key, double survey, double photo,
                                   double badBoundary, double goodBoundary) {
        return new SkinScorePolicy(key, key, survey, photo, 0.7,
                badBoundary, goodBoundary, "skin-score-v1");
    }
}
