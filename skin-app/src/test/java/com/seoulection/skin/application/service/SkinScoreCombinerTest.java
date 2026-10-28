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
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;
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

    @Test
    @DisplayName("★ 추천용 점수는 경계에 맞춰 편다 — 화면에서 Bad 인 사진 색소(0.78, 경계 0.80)도 필요도 0.7 이상이 된다")
    void recommendationScoresFollowBoundaries() {
        var melanin = new SkinScorePolicy("melanin_score", "Pigmentation", 0.0, 1.0, 0.7, 0.80, 0.93, "v1", 0.5, 0.25, 0.75);
        var water = new SkinScorePolicy("water_score", "Hydration", 1.0, 0.0, 0.7, 0.25, 0.75, "v1", 0.5, 0.25, 0.75);
        given(policyRepository.findAll()).willReturn(List.of(melanin, water));
        var photo = List.of(new CategoryScore("melanin_score", 0.78));
        var survey = SurveyDerivedInput.of(List.of(), List.of(new CategoryScore("water_score", 0.2)));

        var display = combiner.combine(photo, survey);
        var recommendation = combiner.combineForRecommendation(photo, survey);

        assertThat(display).as("화면 점수는 그대로")
                .containsExactly(new CategoryScore("melanin_score", 0.78, "bad"), new CategoryScore("water_score", 0.2, "bad"));
        assertThat(recommendation).extracting(CategoryScore::key, CategoryScore::level)
                .containsExactly(tuple("melanin_score", "bad"), tuple("water_score", "bad"));
        assertThat(recommendation.get(0).score()).isCloseTo(0.2925, within(1e-9));
        assertThat(recommendation.get(1).score()).isCloseTo(0.24, within(1e-9));
    }

    @Test
    @DisplayName("비회원 상세가 다시 보낸 원점수는 사진 지표 목록에 있는 것만 사진 경계로 편다")
    void calibrateForRecommendationUsesPhotoBoundariesOnlyForPhotoKeys() {
        var melanin = new SkinScorePolicy("melanin_score", "Pigmentation", 0.0, 1.0, 0.7, 0.80, 0.93, "v1", 0.5, 0.25, 0.75);
        given(policyRepository.findAll()).willReturn(List.of(melanin));
        var scores = List.of(new CategoryScore("melanin_score", 0.78));

        var asPhoto = combiner.calibrateForRecommendation(scores, Set.of("melanin_score"));
        var asSurvey = combiner.calibrateForRecommendation(scores, Set.of());

        assertThat(asPhoto.get(0).level()).isEqualTo("bad");
        assertThat(asPhoto.get(0).score()).isCloseTo(0.2925, within(1e-9));
        assertThat(asSurvey.get(0).level()).as("앱 비회원(설문만)은 설문 경계").isEqualTo("good");
        assertThat(asSurvey.get(0).score()).isCloseTo(0.736, within(1e-9));
    }

    @Test
    void calibratedMapsEachBandLinearly() {
        assertThat(SkinScoreCombiner.calibrated(0.0, 0.80, 0.93)).isEqualTo(0.0);
        assertThat(SkinScoreCombiner.calibrated(0.80, 0.80, 0.93)).isCloseTo(0.3, within(1e-9));
        assertThat(SkinScoreCombiner.calibrated(0.865, 0.80, 0.93)).isCloseTo(0.5, within(1e-9));
        assertThat(SkinScoreCombiner.calibrated(0.93, 0.80, 0.93)).isCloseTo(0.7, within(1e-9));
        assertThat(SkinScoreCombiner.calibrated(1.0, 0.80, 0.93)).isEqualTo(1.0);
        assertThat(SkinScoreCombiner.calibrated(0.4, 0.6, 0.6)).as("경계가 비정상이면 원점수").isEqualTo(0.4);
    }

    private SkinScorePolicy policy(String key, double badBoundary, double goodBoundary) {
        return new SkinScorePolicy(key, key, 0.0, 1.0, 0.7, badBoundary, goodBoundary, "skin-score-v1");
    }

    @Test
    @DisplayName("★ 설문 점수는 설문 경계(25/75)로, 사진 점수는 사진 경계(P30/P70)로 판정한다(V19)")
    void surveyScoresUseSurveyBoundaries() {
        // 여드름: 사진 경계 0.95/1.0 이면 설문 0.5(Mild)가 Bad 가 된다 — 설문 경계 0.25/0.75 로는 Okay.
        var acne = new SkinScorePolicy("acne_score", "Acne", 0.0, 1.0, 0.7, 0.95, 1.0, "v1", 0.5, 0.25, 0.75);
        given(policyRepository.findAll()).willReturn(List.of(acne));
        var survey = new SurveyDerivedInput(List.of(), List.of(new CategoryScore("acne_score", 0.5)), null, Set.of());

        var fromSurveyOnly = combiner.combine(List.of(), survey);
        var fromPhoto = combiner.combine(List.of(new CategoryScore("acne_score", 0.96)), SurveyDerivedInput.of(List.of(), List.of()));

        assertThat(fromSurveyOnly).containsExactly(new CategoryScore("acne_score", 0.5, "okay"));
        assertThat(fromPhoto).containsExactly(new CategoryScore("acne_score", 0.96, "okay"));
    }

    @Test
    @DisplayName("설문 경계가 비어 있으면(V19 전 행) 설문 점수도 사진 경계로 판정한다")
    void missingSurveyBoundaryFallsBackToPhotoBoundary() {
        given(policyRepository.findAll()).willReturn(List.of(policy("acne_score", 0.95, 1.0)));
        var survey = new SurveyDerivedInput(List.of(), List.of(new CategoryScore("acne_score", 0.5)), null, Set.of());

        assertThat(combiner.combine(List.of(), survey)).containsExactly(new CategoryScore("acne_score", 0.5, "bad"));
    }
}
