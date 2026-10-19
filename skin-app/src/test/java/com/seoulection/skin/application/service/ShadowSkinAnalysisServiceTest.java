package com.seoulection.skin.application.service;

import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.dto.result.SkinAnalysisResult;
import com.seoulection.skin.application.dto.result.SkinCategoryReport;
import com.seoulection.skin.application.port.out.SkinAnalysisRawRepository;
import com.seoulection.skin.application.port.out.SkinAnalyzer;
import com.seoulection.skin.domain.entity.SkinAnalysisRaw;
import com.seoulection.skin.domain.enums.SkinCategory;
import com.seoulection.skin.domain.enums.SkinType;
import com.seoulection.skin.domain.exception.SkinAnalysisException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.task.SyncTaskExecutor;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ShadowSkinAnalysisServiceTest {

    private static final Instant AT = Instant.parse("2026-10-20T00:00:00Z");
    private final SkinAnalyzer analyzer = mock(SkinAnalyzer.class);
    private final SkinAnalysisRawRepository raws = mock(SkinAnalysisRawRepository.class);

    private ShadowSkinAnalysisService service(Optional<SkinAnalyzer> shadow) {
        return new ShadowSkinAnalysisService(shadow, raws, new SyncTaskExecutor());
    }

    @Test
    @DisplayName("★ 그림자 분석의 원문을 요청 id 와 함께 Mongo 에 남긴다 — 리포트는 만들지 않는다")
    void savesRawTaggedWithRequestId() {
        var images = new SkinImageSet(new byte[]{1}, new byte[]{2}, new byte[]{3});
        when(analyzer.analyze(images)).thenReturn(new SkinAnalysisResult(
                SkinCategoryReport.of(SkinType.NORMAL, Map.of(SkinCategory.PORES_SCORE, 0.5), AT),
                "ailabtools", AT, org.bson.Document.parse("{\"ok\":true}")));

        service(Optional.of(analyzer)).submit("req-1", images);

        var captor = ArgumentCaptor.forClass(SkinAnalysisRaw.class);
        verify(raws).save(captor.capture());
        assertThat(captor.getValue().requestId()).isEqualTo("req-1");
        assertThat(captor.getValue().provider()).isEqualTo("ailabtools");
        assertThat(captor.getValue().poses()).containsExactly("front", "left", "right");
    }

    @Test
    @DisplayName("그림자 분석기가 없으면 아무것도 하지 않는다")
    void noShadowAnalyzerDoesNothing() {
        service(Optional.empty()).submit("req-1", SkinImageSet.frontOnly(new byte[]{1}));

        verify(raws, never()).save(any());
    }

    @Test
    @DisplayName("그림자 분석이 실패해도 예외를 올리지 않는다 — 비교 자료 한 건이 빠질 뿐이다")
    void failureIsSwallowed() {
        when(analyzer.analyze(any())).thenThrow(
                new SkinAnalysisException(SkinAnalysisException.Reason.NO_FACE, "no face"));

        assertThatCode(() -> service(Optional.of(analyzer)).submit("req-1", SkinImageSet.frontOnly(new byte[]{1})))
                .doesNotThrowAnyException();
        verify(raws, never()).save(any());
    }
}
