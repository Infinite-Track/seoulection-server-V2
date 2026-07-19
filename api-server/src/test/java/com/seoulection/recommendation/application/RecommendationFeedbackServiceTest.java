package com.seoulection.recommendation.application;

import com.seoulection.recommendation.domain.entity.RecommendationBatchFeedback;
import com.seoulection.recommendation.domain.exception.RecommendationHistoryException;
import com.seoulection.recommendation.domain.repository.RecommendationBatchFeedbackRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class RecommendationFeedbackServiceTest {

    private static final UUID BATCH_ID =
            UUID.fromString("550e8400-e29b-41d4-a716-446655440000");

    @Mock
    RecommendationBatchFeedbackRepository repository;

    @InjectMocks
    RecommendationFeedbackService service;

    @Test
    @DisplayName("사용자 소유 추천 배치에 피드백을 처음 저장한다")
    void submit_newFeedback() {
        given(repository.existsBatchByIdAndUserId(BATCH_ID, 7L)).willReturn(true);
        given(repository.findByBatchId(BATCH_ID)).willReturn(Optional.empty());

        service.submit(7L, BATCH_ID, new BigDecimal("4.5"));

        ArgumentCaptor<RecommendationBatchFeedback> captor =
                ArgumentCaptor.forClass(RecommendationBatchFeedback.class);
        then(repository).should().save(captor.capture());
        RecommendationBatchFeedback saved = captor.getValue();
        assertThat(saved.batchId()).isEqualTo(BATCH_ID);
        assertThat(saved.score()).isEqualByComparingTo("4.5");
        assertThat(saved.createdAt()).isEqualTo(saved.updatedAt());
    }

    @Test
    @DisplayName("같은 배치에는 피드백을 한 번만 제출할 수 있다")
    void submit_existingFeedback_isRejected() {
        Instant createdAt = Instant.parse("2026-07-17T03:00:00Z");
        RecommendationBatchFeedback existing = RecommendationBatchFeedback.create(
                BATCH_ID,
                new BigDecimal("3.0"),
                createdAt
        );
        given(repository.existsBatchByIdAndUserId(BATCH_ID, 7L)).willReturn(true);
        given(repository.findByBatchId(BATCH_ID)).willReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.submit(7L, BATCH_ID, new BigDecimal("4.0")))
                .isInstanceOf(RecommendationHistoryException.class)
                .extracting(e -> ((RecommendationHistoryException) e).reason())
                .isEqualTo(RecommendationHistoryException.Reason.FEEDBACK_ALREADY_SUBMITTED);

        then(repository).should().existsBatchByIdAndUserId(BATCH_ID, 7L);
        then(repository).should().findByBatchId(BATCH_ID);
        then(repository).shouldHaveNoMoreInteractions();
    }

    @Test
    @DisplayName("다른 사용자의 추천 배치에는 피드백을 저장하지 않는다")
    void submit_notOwnedBatch() {
        given(repository.existsBatchByIdAndUserId(BATCH_ID, 7L)).willReturn(false);

        assertThatThrownBy(() -> service.submit(7L, BATCH_ID, new BigDecimal("4.5")))
                .isInstanceOf(RecommendationHistoryException.class)
                .extracting(e -> ((RecommendationHistoryException) e).reason())
                .isEqualTo(RecommendationHistoryException.Reason.RECOMMENDATION_BATCH_NOT_FOUND);

        then(repository).should().existsBatchByIdAndUserId(BATCH_ID, 7L);
        then(repository).shouldHaveNoMoreInteractions();
    }

    @Test
    @DisplayName("피드백은 0.5점 단위만 허용한다")
    void submit_invalidScoreStep() {
        assertThatThrownBy(() -> service.submit(7L, BATCH_ID, new BigDecimal("4.7")))
                .isInstanceOf(RecommendationHistoryException.class)
                .extracting(e -> ((RecommendationHistoryException) e).reason())
                .isEqualTo(RecommendationHistoryException.Reason.INVALID_FEEDBACK_SCORE);

        then(repository).shouldHaveNoInteractions();
    }
}
