package com.seoulection.feedback.application.service;

import com.seoulection.feedback.application.port.out.FeedbackRepository;
import com.seoulection.feedback.domain.entity.Feedback;
import com.seoulection.feedback.domain.entity.FeedbackSource;
import com.seoulection.skin.application.port.out.SkinReportRepository;
import com.seoulection.skin.domain.entity.SkinReport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FeedbackServiceTest {

    private final FeedbackRepository repository = mock(FeedbackRepository.class);
    private final SkinReportRepository reports = mock(SkinReportRepository.class);
    private final FeedbackService service = new FeedbackService(repository, reports);

    private static SkinReport reportOf(long userId) {
        return new SkinReport(5L, userId, null, "model", null, null, List.of(), Instant.now(), null);
    }

    private Feedback saved() {
        var captor = ArgumentCaptor.forClass(Feedback.class);
        verify(repository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("비회원 피드백은 분석 id 만 남기고 리포트 id 는 버린다")
    void guestKeepsAnalysisIdOnly() {
        service.submit(null, FeedbackSource.PHOTO_RECOMMENDATION, "  nice  ", 5L, "a-1");

        Feedback feedback = saved();
        assertThat(feedback.userId()).isNull();
        assertThat(feedback.skinReportId()).isNull();
        assertThat(feedback.guestAnalysisId()).isEqualTo("a-1");
        assertThat(feedback.message()).isEqualTo("nice");
    }

    @Test
    @DisplayName("회원 피드백은 자기 리포트일 때만 리포트 id 를 남기고, 비회원 분석 id 는 버린다")
    void memberKeepsOwnReportOnly() {
        when(reports.findById(5L)).thenReturn(Optional.of(reportOf(7L)));
        when(reports.findById(6L)).thenReturn(Optional.of(reportOf(99L)));

        service.submit(7L, FeedbackSource.MEMBER_RECOMMENDATION, "ok", 5L, "a-1");
        Feedback own = saved();
        assertThat(own.skinReportId()).isEqualTo(5L);
        assertThat(own.guestAnalysisId()).isNull();

        var other = new FeedbackService(repository, reports);
        org.mockito.Mockito.clearInvocations(repository);
        other.submit(7L, FeedbackSource.MEMBER_RECOMMENDATION, "ok", 6L, null);
        assertThat(saved().skinReportId()).as("남의 리포트 id 는 무시").isNull();
    }

    @Test
    @DisplayName("보냈는지 조회: 남의 리포트는 저장소를 보지도 않고 false")
    void statusHidesOthersReports() {
        when(reports.findById(6L)).thenReturn(Optional.of(reportOf(99L)));

        assertThat(service.hasSubmitted(7L, 6L)).isFalse();
        verify(repository, never()).existsRefinedOrMemberFeedback(anyLong(), any());
    }

    @Test
    @DisplayName("보냈는지 조회: 자기 리포트면 정교화·회원 추천 피드백이 있는지로 답한다")
    void statusForOwnReport() {
        when(reports.findById(5L)).thenReturn(Optional.of(reportOf(7L)));
        when(repository.existsRefinedOrMemberFeedback(7L, 5L)).thenReturn(true);

        assertThat(service.hasSubmitted(7L, 5L)).isTrue();
    }
}
