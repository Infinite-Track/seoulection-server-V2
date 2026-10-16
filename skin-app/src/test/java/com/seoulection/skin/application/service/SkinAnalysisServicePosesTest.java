package com.seoulection.skin.application.service;

import com.seoulection.common.ratelimit.RateLimiter;
import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.dto.result.SkinAnalysisResult;
import com.seoulection.skin.application.dto.result.SkinCategoryReport;
import com.seoulection.skin.domain.entity.SkinAnalysisRaw;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.enums.SkinCategory;
import com.seoulection.skin.domain.enums.SkinType;
import com.seoulection.skin.application.port.out.SkinAnalysisRawRepository;
import com.seoulection.skin.application.port.out.SkinAnalyzer;
import com.seoulection.skin.application.port.out.SkinReportRepository;
import com.seoulection.survey.application.service.SurveyFeatureResolver;
import com.seoulection.survey.application.dto.result.SurveyDerivedInput;
import com.seoulection.skin.domain.exception.SkinAnalysisException;
import com.seoulection.skin.domain.exception.SkinAnalysisException.Reason;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 서비스가 분석기에 사진 묶음을 그대로 넘기고, 원본 보관 시 {@code poses}를 남기는지.
 * (컨트롤러 테스트는 원본이 없는 MockSkinAnalyzer라 이 경로를 못 본다.)
 */
class SkinAnalysisServicePosesTest {

    private static final byte[] PHOTO = "photo".getBytes();

    private final SkinAnalyzer analyzer = mock(SkinAnalyzer.class);
    private final SkinAnalysisRawRepository rawRepository = mock(SkinAnalysisRawRepository.class);
    private final SkinReportRepository reportRepository = mock(SkinReportRepository.class);
    private final RateLimiter rateLimiter = mock(RateLimiter.class);
    private final SurveyFeatureResolver surveyFeatureResolver = mock(SurveyFeatureResolver.class);
    private final SkinScoreCombiner combiner = mock(SkinScoreCombiner.class);

    private SkinAnalysisService service;

    @BeforeEach
    void setUp() {
        service = new SkinAnalysisService(analyzer, rawRepository, reportRepository,
                rateLimiter, surveyFeatureResolver, combiner);
        ReflectionTestUtils.setField(service, "analyzeLimit", 2);
        ReflectionTestUtils.setField(service, "analyzeWindow", Duration.ofDays(7));

        when(rateLimiter.tryConsume(anyString(), anyInt(), any()))
                .thenReturn(new RateLimiter.Decision(true, Duration.ZERO));
        when(surveyFeatureResolver.resolve(anyLong()))
                .thenReturn(SurveyDerivedInput.of(List.of(), List.of()));
        when(combiner.combine(anyList(), any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(rawRepository.save(any(SkinAnalysisRaw.class))).thenAnswer(invocation -> {
            SkinAnalysisRaw raw = invocation.getArgument(0);
            return new SkinAnalysisRaw("raw-1", raw.provider(), raw.analyzedAt(), raw.rawResponse(), raw.poses());
        });
        when(reportRepository.save(any(SkinReport.class))).thenAnswer(invocation -> {
            SkinReport r = invocation.getArgument(0);
            return new SkinReport(1L, r.userId(), r.rawId(), r.skinType(), r.skinTypeCode(),
                    r.categories(), r.topConcerns(), r.analyzedAt(), r.photoSharpness(), null);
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
        verify(analyzer, times(1)).analyze(images);
        verify(rateLimiter, times(1)).tryConsume(anyString(), anyInt(), any());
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

    @Test
    @DisplayName("★ 얼굴 미검출이면 방금 쓴 1회를 되돌리고, 예외는 그대로 올린다")
    void noFace_refundsQuota() {
        SkinImageSet images = SkinImageSet.frontOnly(PHOTO);
        when(analyzer.analyze(images)).thenThrow(new SkinAnalysisException(Reason.NO_FACE, "422"));

        assertThatThrownBy(() -> service.analyze(images, 7L, null))
                .isInstanceOf(SkinAnalysisException.class)
                .extracting(e -> ((SkinAnalysisException) e).reason()).isEqualTo(Reason.NO_FACE);

        // 차감과 같은 키여야 실제로 돌아간다 — 키가 어긋나면 되돌림이 허공에 간다.
        verify(rateLimiter).tryConsume(org.mockito.ArgumentMatchers.eq("analyze:user:7"), anyInt(), any());
        verify(rateLimiter).refund("analyze:user:7");
    }

    @ParameterizedTest
    @EnumSource(Reason.class)
    @DisplayName("★ 사진 형식 거절·분석기 장애 등 모든 분석 실패는 되돌린다 — 결과 없이 횟수만 잃지 않게")
    void everyAnalysisFailure_refundsQuota(Reason reason) {
        SkinImageSet images = SkinImageSet.frontOnly(PHOTO);
        when(analyzer.analyze(images)).thenThrow(new SkinAnalysisException(reason, "detail"));

        assertThatThrownBy(() -> service.analyze(images, 7L, null))
                .isInstanceOf(SkinAnalysisException.class)
                .extracting(e -> ((SkinAnalysisException) e).reason()).isEqualTo(reason);

        verify(rateLimiter).refund("analyze:user:7");
    }

    @Test
    @DisplayName("되돌림이 실패해도(Redis 장애) 사용자는 500이 아니라 얼굴 미검출 안내를 받는다")
    void refundFailure_doesNotMaskNoFace() {
        SkinImageSet images = SkinImageSet.frontOnly(PHOTO);
        when(analyzer.analyze(images)).thenThrow(new SkinAnalysisException(Reason.NO_FACE, "422"));
        doThrow(new IllegalStateException("redis down")).when(rateLimiter).refund(anyString());

        assertThatThrownBy(() -> service.analyze(images, 7L, null))
                .isInstanceOf(SkinAnalysisException.class)
                .extracting(e -> ((SkinAnalysisException) e).reason()).isEqualTo(Reason.NO_FACE);
    }

    @Test
    @DisplayName("성공한 분석은 되돌리지 않는다")
    void success_doesNotRefund() {
        SkinImageSet images = SkinImageSet.frontOnly(PHOTO);
        when(analyzer.analyze(images)).thenReturn(resultWithRaw());

        service.analyze(images, 7L, null);

        verify(rateLimiter, never()).refund(anyString());
    }
}
