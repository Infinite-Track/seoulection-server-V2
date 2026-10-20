package com.seoulection.skin.application.service;

import com.seoulection.feedback.application.port.out.FeedbackRepository;
import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.dto.result.SkinAnalysisResult;
import com.seoulection.skin.application.dto.result.SkinCategoryReport;
import com.seoulection.skin.application.port.out.GuestAnalysisClaimRegistry;
import com.seoulection.skin.application.port.out.SkinAnalyzer;
import com.seoulection.skin.application.port.out.SkinReportRepository;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.enums.SkinType;
import com.seoulection.skin.domain.exception.GuestAnalysisAlreadyClaimedException;
import com.seoulection.skin.domain.vo.CategoryScore;
import com.seoulection.survey.application.dto.result.SurveyDerivedInput;
import com.seoulection.survey.application.service.SurveyFeatureResolver;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GuestSkinAnalysisServiceTest {

    private static final Instant AT = Instant.parse("2026-10-21T01:00:00Z");
    private static final SkinImageSet IMAGES = SkinImageSet.frontOnly(new byte[]{1});

    private final SkinAnalyzer analyzer = mock(SkinAnalyzer.class);
    private final SkinScoreCombiner combiner = mock(SkinScoreCombiner.class);
    private final GuestAnalysisClaimCodec codec =
            new GuestAnalysisClaimCodec("test-secret-that-is-at-least-32-bytes-long!!", Duration.ofHours(2));
    private final GuestAnalysisClaimRegistry registry = mock(GuestAnalysisClaimRegistry.class);
    private final SkinReportRepository reports = mock(SkinReportRepository.class);
    private final SurveyFeatureResolver surveys = mock(SurveyFeatureResolver.class);
    private final FeedbackRepository feedback = mock(FeedbackRepository.class);
    private final GuestSkinAnalysisService service =
            new GuestSkinAnalysisService(analyzer, combiner, codec, registry, reports, surveys, feedback);

    @BeforeEach
    void setUp() {
        when(combiner.combine(anyList(), any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(reports.save(any())).thenAnswer(invocation -> {
            SkinReport r = invocation.getArgument(0);
            return new SkinReport(77L, r.userId(), r.rawId(), r.provider(), r.modelVersion(), r.skinTypeCode(),
                    r.categories(), r.analyzedAt(), r.photoSharpness());
        });
    }

    private void modelReturns() {
        when(analyzer.analyze(IMAGES)).thenReturn(new SkinAnalysisResult(
                new SkinCategoryReport(null, List.of(new CategoryScore("pores_score", 0.4),
                        new CategoryScore("wrinkle_score", 0.7)), AT),
                "model", AT, new Document("model_version", "skin v2 2026-10-04")));
    }

    @Test
    @DisplayName("★ 비회원 분석: 아무것도 저장하지 않고 사진 지표·신뢰 지표·저장 티켓·분석 id 를 준다")
    void analyzeStoresNothing() {
        modelReturns();

        var result = service.analyze(IMAGES);

        assertThat(result.skinReportId()).isNull();
        assertThat(result.skinType()).isNull();
        assertThat(result.trustedCategoryKeys()).containsExactly("pores_score", "wrinkle_score");
        assertThat(result.claimToken()).isNotBlank();
        assertThat(codec.verify(result.claimToken()).analysisId()).isEqualTo(result.analysisId());
        assertThat(codec.verify(result.claimToken()).modelVersion()).isEqualTo("skin v2 2026-10-04");
        verify(reports, never()).save(any());
    }

    @Test
    @DisplayName("AILabTools 가 준 CORE(수분)는 비회원 결과·티켓에서도 빠진다")
    void analyzeDropsUntrustedPhotoValues() {
        when(analyzer.analyze(IMAGES)).thenReturn(new SkinAnalysisResult(
                new SkinCategoryReport(SkinType.DRY, List.of(new CategoryScore("water_score", 0.3),
                        new CategoryScore("acne_score", 0.5)), AT), "ailabtools", AT, new Document()));

        var result = service.analyze(IMAGES);

        assertThat(result.trustedCategoryKeys()).containsExactly("acne_score");
        assertThat(result.skinType()).isEqualTo("Dry");
        assertThat(codec.verify(result.claimToken()).categories()).extracting(CategoryScore::key).containsExactly("acne_score");
    }

    @Test
    @DisplayName("★ 저장: 1회 사용 처리 뒤 공급자·모델 버전 꼬리표로 리포트를 만들고, 피부 타입은 설문에서 채운다")
    void claimSavesReport() {
        modelReturns();
        String token = service.analyze(IMAGES).claimToken();
        when(registry.markUsed(anyString(), any())).thenReturn(true);
        when(surveys.resolve(9L)).thenReturn(new SurveyDerivedInput(List.of(), List.of(), "oily"));

        var result = service.claim(token, 9L);

        var captor = ArgumentCaptor.forClass(SkinReport.class);
        verify(reports).save(captor.capture());
        SkinReport saved = captor.getValue();
        assertThat(saved.userId()).isEqualTo(9L);
        assertThat(saved.rawId()).isNull();
        assertThat(saved.provider()).isEqualTo("model");
        assertThat(saved.modelVersion()).isEqualTo("skin v2 2026-10-04");
        assertThat(saved.skinTypeCode()).isEqualTo("oily");
        assertThat(saved.analyzedAt()).isEqualTo(AT);
        assertThat(result.skinReportId()).isEqualTo(77L);
        verify(feedback).attachGuestFeedback(codec.verify(token).analysisId(), 9L, 77L);
    }

    @Test
    @DisplayName("🔴 같은 티켓을 두 번 보내면 409 — 리포트를 두 번 만들지 않는다")
    void claimTwiceIsRejected() {
        modelReturns();
        String token = service.analyze(IMAGES).claimToken();
        when(registry.markUsed(anyString(), any())).thenReturn(false);

        assertThatThrownBy(() -> service.claim(token, 9L)).isInstanceOf(GuestAnalysisAlreadyClaimedException.class);
        verify(reports, never()).save(any());
        verify(feedback, never()).attachGuestFeedback(anyString(), any(), any());
    }

    @Test
    @DisplayName("깨진 티켓은 1회 사용 기록도 남기지 않고 400")
    void invalidTokenIsRejectedBeforeMarking() {
        assertThatThrownBy(() -> service.claim("not-a-token", 9L)).isInstanceOf(IllegalArgumentException.class);
        verify(registry, never()).markUsed(anyString(), any());
    }
}
