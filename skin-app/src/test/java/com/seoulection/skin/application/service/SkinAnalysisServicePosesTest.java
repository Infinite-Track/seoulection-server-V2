package com.seoulection.skin.application.service;

import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.dto.result.SkinAnalysisResult;
import com.seoulection.skin.application.dto.result.SkinCategoryReport;
import com.seoulection.skin.application.port.out.SkinAnalysisRawRepository;
import com.seoulection.skin.application.port.out.SkinAnalyzer;
import com.seoulection.skin.application.port.out.SkinReportRepository;
import com.seoulection.skin.domain.entity.SkinAnalysisRaw;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.enums.SkinCategory;
import com.seoulection.skin.domain.enums.SkinType;
import com.seoulection.skin.domain.exception.SkinAnalysisException;
import com.seoulection.skin.domain.exception.SkinAnalysisException.Reason;
import com.seoulection.survey.application.dto.result.SurveyDerivedInput;
import com.seoulection.survey.application.service.SurveyFeatureResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 동기 분석 서비스 — 분석기에 사진 묶음을 그대로 넘기고, 원본에 {@code poses}, 리포트에 공급자 꼬리표를 남기며,
 * 실패하면 횟수를 돌려주는지. (컨트롤러 테스트는 원본이 없는 MockSkinAnalyzer라 이 경로를 못 본다.)
 */
class SkinAnalysisServicePosesTest {

    private static final byte[] PHOTO = "photo".getBytes();

    private final SkinAnalyzer analyzer = mock(SkinAnalyzer.class);
    private final SkinAnalysisRawRepository rawRepository = mock(SkinAnalysisRawRepository.class);
    private final SkinReportRepository reportRepository = mock(SkinReportRepository.class);
    private final SkinAnalysisQuota quota = mock(SkinAnalysisQuota.class);
    private final SurveyFeatureResolver surveyFeatureResolver = mock(SurveyFeatureResolver.class);
    private final SkinScoreCombiner combiner = mock(SkinScoreCombiner.class);

    private SkinAnalysisService service;

    @BeforeEach
    void setUp() {
        service = new SkinAnalysisService(analyzer, rawRepository, reportRepository,
                quota, surveyFeatureResolver, combiner);

        when(surveyFeatureResolver.resolve(anyLong()))
                .thenReturn(SurveyDerivedInput.of(List.of(), List.of()));
        when(combiner.combine(anyList(), any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(rawRepository.save(any(SkinAnalysisRaw.class))).thenAnswer(invocation -> {
            SkinAnalysisRaw raw = invocation.getArgument(0);
            return new SkinAnalysisRaw("raw-1", raw.provider(), raw.modelVersion(), raw.requestId(),
                    raw.analyzedAt(), raw.rawResponse(), raw.poses());
        });
        when(reportRepository.save(any(SkinReport.class))).thenAnswer(invocation -> {
            SkinReport r = invocation.getArgument(0);
            return new SkinReport(1L, r.userId(), r.rawId(), r.provider(), r.modelVersion(), r.skinTypeCode(),
                    r.categories(), r.analyzedAt(), r.photoSharpness());
        });
    }

    private SkinAnalysisResult resultWithRaw() {
        Map<SkinCategory, Double> scores = new EnumMap<>(SkinCategory.class);
        for (SkinCategory c : SkinCategory.values()) {
            scores.put(c, 0.7);
        }
        Instant at = Instant.parse("2026-09-25T00:00:00Z");
        return new SkinAnalysisResult(SkinCategoryReport.of(SkinType.NORMAL, scores, at),
                "ailabtools", at, org.bson.Document.parse("{\"ok\":true}"));
    }

    @Test
    @DisplayName("3장 분석이면 원본에 poses=[front,left,right]를 남기고, 분석기 호출·횟수 차감은 1회다")
    void threeShots_recordsPoses() {
        SkinImageSet images = new SkinImageSet(PHOTO, PHOTO, PHOTO);
        when(analyzer.analyze(images)).thenReturn(resultWithRaw());

        service.analyze(images, 1L, null);

        ArgumentCaptor<SkinAnalysisRaw> captor = ArgumentCaptor.forClass(SkinAnalysisRaw.class);
        verify(rawRepository).save(captor.capture());
        assertThat(captor.getValue().poses()).containsExactly("front", "left", "right");
        assertThat(captor.getValue().requestId()).as("동기 경로는 요청 id 가 없다").isNull();
        verify(analyzer, times(1)).analyze(images);
        verify(quota, times(1)).consume(1L);
    }

    @Test
    @DisplayName("리포트에 분석기 꼬리표(provider)와 원본 id, 피부 타입 코드를 남긴다. 설문 값은 저장하지 않는다")
    void report_carriesProviderTag() {
        SkinImageSet images = SkinImageSet.frontOnly(PHOTO);
        when(analyzer.analyze(images)).thenReturn(resultWithRaw());

        var result = service.analyze(images, 1L, 0.8);

        ArgumentCaptor<SkinReport> captor = ArgumentCaptor.forClass(SkinReport.class);
        verify(reportRepository).save(captor.capture());
        SkinReport saved = captor.getValue();
        assertThat(saved.provider()).isEqualTo("ailabtools");
        assertThat(saved.modelVersion()).isNull();
        assertThat(saved.rawId()).isEqualTo("raw-1");
        assertThat(saved.skinTypeCode()).isEqualTo("normal");
        assertThat(saved.photoSharpness()).isEqualTo(0.8);
        assertThat(saved.categories()).hasSize(10);
        assertThat(result.skinReportId()).isEqualTo(1L);
        assertThat(result.skinType()).isEqualTo("Normal");
    }

    @Test
    @DisplayName("1장 분석이면 원본에 poses=[front]를 남긴다")
    void frontOnly_recordsFrontPose() {
        SkinImageSet images = SkinImageSet.frontOnly(PHOTO);
        when(analyzer.analyze(images)).thenReturn(resultWithRaw());

        service.analyze(images, 1L, null);

        ArgumentCaptor<SkinAnalysisRaw> captor = ArgumentCaptor.forClass(SkinAnalysisRaw.class);
        verify(rawRepository).save(captor.capture());
        assertThat(captor.getValue().poses()).containsExactly("front");
    }

    @ParameterizedTest
    @EnumSource(Reason.class)
    @DisplayName("★ 얼굴 미검출·형식 거절·분석기 장애 등 모든 분석 실패는 횟수를 되돌리고 예외는 그대로 올린다")
    void everyAnalysisFailure_refundsQuota(Reason reason) {
        SkinImageSet images = SkinImageSet.frontOnly(PHOTO);
        when(analyzer.analyze(images)).thenThrow(new SkinAnalysisException(reason, "detail"));

        assertThatThrownBy(() -> service.analyze(images, 7L, null))
                .isInstanceOf(SkinAnalysisException.class)
                .extracting(e -> ((SkinAnalysisException) e).reason()).isEqualTo(reason);

        verify(quota).consume(7L);
        verify(quota).refund(7L, reason.name());
        verify(reportRepository, never()).save(any());
    }

    @Test
    @DisplayName("성공한 분석은 되돌리지 않는다")
    void success_doesNotRefund() {
        SkinImageSet images = SkinImageSet.frontOnly(PHOTO);
        when(analyzer.analyze(images)).thenReturn(resultWithRaw());

        service.analyze(images, 7L, null);

        verify(quota, never()).refund(anyLong(), anyString());
    }
}
