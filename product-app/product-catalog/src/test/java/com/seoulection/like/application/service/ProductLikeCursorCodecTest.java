package com.seoulection.like.application.service;

import com.seoulection.like.domain.exception.ProductLikeException;
import com.seoulection.like.domain.vo.ProductLikeCursor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductLikeCursorCodecTest {

    private final ProductLikeCursorCodec codec = new ProductLikeCursorCodec();

    @Test
    @DisplayName("좋아요 시각과 상품 ID 커서를 왕복 변환한다")
    void encodeAndDecode() {
        ProductLikeCursor cursor = new ProductLikeCursor(
                Instant.parse("2026-07-19T10:00:00Z"),
                "70711f25766cca221fe02fbe"
        );

        assertThat(codec.decode(codec.encode(cursor))).isEqualTo(cursor);
    }

    @Test
    @DisplayName("올바르지 않은 좋아요 이력 커서는 거절한다")
    void rejectInvalidCursor() {
        assertThatThrownBy(() -> codec.decode("not-a-valid-cursor"))
                .isInstanceOf(ProductLikeException.class)
                .extracting(e -> ((ProductLikeException) e).reason())
                .isEqualTo(ProductLikeException.Reason.INVALID_CURSOR);
    }
}
