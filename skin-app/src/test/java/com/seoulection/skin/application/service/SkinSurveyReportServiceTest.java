package com.seoulection.skin.application.service;

import com.seoulection.skin.application.dto.result.SkinAnalysisReportResult;
import com.seoulection.skin.application.port.out.SkinReportRepository;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.enums.SkinReportSource;
import com.seoulection.skin.domain.exception.SurveyNotSubmittedException;
import com.seoulection.skin.domain.vo.CategoryScore;
import com.seoulection.survey.application.dto.result.SurveyDerivedInput;
import com.seoulection.survey.application.service.SurveyFeatureResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class SkinSurveyReportServiceTest {

    private static final Long USER_ID = 7L;

    @Mock
    SkinReportRepository skinReportRepository;

    @Mock
    SurveyFeatureResolver surveyFeatureResolver;

    @Mock
    SkinScoreCombiner skinScoreCombiner;

    SkinSurveyReportService service;

    @BeforeEach
    void setUp() {
        service = new SkinSurveyReportService(skinReportRepository, surveyFeatureResolver, skinScoreCombiner);
    }

    @Test
    @DisplayName("사진 지표·분석기 없이 설문 피부 타입을 담은 SURVEY 리포트를 저장하고, 최신 설문과 합친 점수를 돌려준다")
    void create_savesSurveyOnlyReport() {
        List<CategoryScore> surveyScores = List.of(
                new CategoryScore("water_score", 0.2, "bad"),
                new CategoryScore("acne_score", 0.9, "good"),
                new CategoryScore("pores_score", 0.4, "okay"));
        SurveyDerivedInput surveyInput = surveyInput(surveyScores, "oily");
        given(surveyFeatureResolver.resolve(USER_ID)).willReturn(surveyInput);
        given(skinReportRepository.save(any())).willAnswer(invocation -> {
            SkinReport r = invocation.getArgument(0);
            return new SkinReport(99L, r.userId(), r.rawId(), r.provider(), r.modelVersion(), r.skinTypeCode(),
                    r.categories(), r.analyzedAt(), r.photoSharpness(), r.source());
        });
        given(skinScoreCombiner.combine(List.of(), surveyInput)).willReturn(surveyScores);

        SkinAnalysisReportResult result = service.create(USER_ID);

        ArgumentCaptor<SkinReport> saved = ArgumentCaptor.forClass(SkinReport.class);
        then(skinReportRepository).should().save(saved.capture());
        assertThat(saved.getValue().source()).isEqualTo(SkinReportSource.SURVEY);
        assertThat(saved.getValue().provider()).isNull();
        assertThat(saved.getValue().categories()).isEmpty();
        assertThat(saved.getValue().skinTypeCode()).isEqualTo("oily");

        assertThat(result.skinReportId()).isEqualTo(99L);
        assertThat(result.source()).isEqualTo("SURVEY");
        assertThat(result.topConcerns()).containsExactly("water_score", "pores_score", "acne_score");
    }

    @Test
    @DisplayName("점수로 바꿀 설문 답이 없으면 리포트를 만들지 않는다")
    void create_withoutSurvey_rejects() {
        given(surveyFeatureResolver.resolve(USER_ID)).willReturn(surveyInput(List.of(), null));

        assertThatThrownBy(() -> service.create(USER_ID)).isInstanceOf(SurveyNotSubmittedException.class);
        then(skinReportRepository).should(never()).save(any());
    }

    private static SurveyDerivedInput surveyInput(List<CategoryScore> scores, String skinTypeCode) {
        return new SurveyDerivedInput(List.of(), scores, skinTypeCode, Set.of(), List.of(), List.of());
    }
}
