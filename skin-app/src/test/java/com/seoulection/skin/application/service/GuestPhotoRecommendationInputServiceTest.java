package com.seoulection.skin.application.service;

import com.seoulection.skin.application.port.out.SkinAnalyzerFeatureRepository;
import com.seoulection.skin.domain.vo.CategoryScore;
import com.seoulection.survey.application.dto.command.SubmitSurveyCommand;
import com.seoulection.survey.application.dto.result.SurveyDerivedInput;
import com.seoulection.survey.application.service.SurveyFeatureResolver;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GuestPhotoRecommendationInputServiceTest {

    private final SurveyFeatureResolver resolver = mock(SurveyFeatureResolver.class);
    private final SkinScoreCombiner combiner = mock(SkinScoreCombiner.class);

    private final SkinAnalyzerFeatureRepository featureRepository = mock(SkinAnalyzerFeatureRepository.class);

    /** 어드민 행이 없는 상태 — 카탈로그가 enum 고정 목록으로 떨어진다(배포 직후와 같다). */
    private GuestPhotoRecommendationInputService service(String guestAnalyzer) {
        when(combiner.combine(anyList(), any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(featureRepository.findTrustedKeys(guestAnalyzer)).thenReturn(List.of());
        return new GuestPhotoRecommendationInputService(resolver, combiner,
                new SkinAnalyzerFeatureCatalog(featureRepository, guestAnalyzer));
    }

    private static final List<CategoryScore> PHOTO = List.of(
            new CategoryScore("pores_score", 0.4), new CategoryScore("acne_score", 0.3),
            new CategoryScore("water_score", 0.9), new CategoryScore("wrinkle_score", 0.7, "good"));

    @Test
    @DisplayName("★ 자체 모델이면 사진 지표는 모공·주름·색소만 쓴다 — 여드름·수분은 클라이언트가 보내도 버린다")
    void keepsOnlyTrustedKeysOfGuestAnalyzer() {
        var result = service("model").resolve(null, PHOTO, List.of(), List.of());

        assertThat(result.categories()).extracting(CategoryScore::key).containsExactly("pores_score", "wrinkle_score");
        assertThat(result.categories()).as("클라이언트가 보낸 level 은 믿지 않는다").allSatisfy(c -> assertThat(c.level()).isNull());
        assertThat(result.trustedCategoryKeys()).containsExactly("pores_score", "wrinkle_score");
        verify(resolver, never()).resolveFromSubmission(anyList(), anyList());
    }

    @Test
    @DisplayName("AILabTools 면 여드름도 사진 값으로 쓴다(CORE 인 수분은 여전히 아니다)")
    void ailabtoolsTrustsAcne() {
        var result = service("ailabtools").resolve("dry", PHOTO, List.of(), List.of());

        assertThat(result.trustedCategoryKeys()).containsExactly("pores_score", "acne_score", "wrinkle_score");
        assertThat(result.skinTypeCode()).isEqualTo("dry");
    }

    @Test
    @DisplayName("설문 답이 오면 회원과 같은 병합기로 합치고, 피부 타입은 설문이 우선이다")
    void refinesWithSurvey() {
        var answers = List.of(new SubmitSurveyCommand.AnswerInput("SKIN_TYPE_CHECK", List.of("oily")));
        var survey = new SurveyDerivedInput(List.of("FRAGRANCE"), List.of(new CategoryScore("acne_score", 0.2)), "oily");
        when(resolver.resolveFromSubmission(List.of("FRAGRANCE"), answers)).thenReturn(survey);

        var result = service("model").resolve("dry", PHOTO, List.of("FRAGRANCE"), answers);

        var surveyCaptor = ArgumentCaptor.forClass(SurveyDerivedInput.class);
        verify(combiner).combine(anyList(), surveyCaptor.capture());
        assertThat(surveyCaptor.getValue()).isSameAs(survey);
        assertThat(result.skinTypeCode()).isEqualTo("oily");
        assertThat(result.avoidances()).containsExactly("FRAGRANCE");
    }

    @Test
    @DisplayName("모르는 지표 키나 0~1 밖의 점수는 거절한다(400)")
    void rejectsInvalidCategories() {
        var svc = service("model");

        assertThatThrownBy(() -> svc.resolve(null, List.of(new CategoryScore("unknown", 0.5)), List.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> svc.resolve(null, List.of(new CategoryScore("pores_score", 1.5)), List.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("비회원 분석기 설정이 틀리면 기동 실패")
    void unknownGuestAnalyzerFailsFast() {
        assertThatThrownBy(() -> new SkinAnalyzerFeatureCatalog(featureRepository, "none"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("★ 어드민이 분석기 신뢰 지표를 바꾸면 enum 과 무관하게 그 목록을 쓴다(V18)")
    void adminRowsOverrideEnumList() {
        when(combiner.combine(anyList(), any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(featureRepository.findTrustedKeys("model")).thenReturn(List.of("acne_score", "pores_score"));
        var svc = new GuestPhotoRecommendationInputService(resolver, combiner,
                new SkinAnalyzerFeatureCatalog(featureRepository, "model"));

        var result = svc.resolve(null, PHOTO, List.of(), List.of());

        // 순서는 enum 목록 순서(모공 → 주름 → 색소)를 따르고, 새로 켠 여드름은 뒤에.
        assertThat(result.trustedCategoryKeys()).containsExactly("pores_score", "acne_score");
    }
}
