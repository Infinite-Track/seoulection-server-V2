package com.seoulection.recommendation.application;

import com.seoulection.recommendation.domain.exception.RecommendationHistoryException;
import com.seoulection.recommendation.domain.vo.RecommendationHistoryCursor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RecommendationHistoryCursorCodecTest {

    private final RecommendationHistoryCursorCodec codec = new RecommendationHistoryCursorCodec();

    @Test
    @DisplayName("추천 시각과 item ID 복합 커서를 손실 없이 인코딩하고 복원한다")
    void encodeAndDecode() {
        RecommendationHistoryCursor cursor = new RecommendationHistoryCursor(
                Instant.parse("2026-07-17T03:00:00.123456Z"),
                42L
        );

        assertThat(codec.decode(codec.encode(cursor))).isEqualTo(cursor);
    }

    @Test
    @DisplayName("조작되거나 깨진 커서는 거부한다")
    void invalidCursor() {
        assertThatThrownBy(() -> codec.decode("not-a-valid-cursor"))
                .isInstanceOf(RecommendationHistoryException.class)
                .extracting(e -> ((RecommendationHistoryException) e).reason())
                .isEqualTo(RecommendationHistoryException.Reason.INVALID_CURSOR);
    }
}
