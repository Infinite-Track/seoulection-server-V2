package com.seoulection.skin.application.dto.command;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SkinImageSetTest {

    private static final byte[] PHOTO = "photo".getBytes();

    @Test
    @DisplayName("정면만 있으면 1장 묶음 — 측면 없음, poses는 front 하나")
    void frontOnly() {
        SkinImageSet images = SkinImageSet.frontOnly(PHOTO);

        assertThat(images.hasSides()).isFalse();
        assertThat(images.poses()).containsExactly("front");
    }

    @Test
    @DisplayName("정면 + 좌·우면 3장 묶음 — poses는 front, left, right")
    void withSides() {
        SkinImageSet images = new SkinImageSet(PHOTO, PHOTO, PHOTO);

        assertThat(images.hasSides()).isTrue();
        assertThat(images.poses()).containsExactly("front", "left", "right");
    }

    @Test
    @DisplayName("정면이 없거나 비어 있으면 거절한다")
    void rejectsMissingFront() {
        assertThatThrownBy(() -> new SkinImageSet(null, PHOTO, PHOTO))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SkinImageSet(new byte[0], null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("측면이 한쪽만 오면 거절한다 — 1장 또는 3장만 허용")
    void rejectsOneSide() {
        assertThatThrownBy(() -> new SkinImageSet(PHOTO, PHOTO, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("both left and right");
        assertThatThrownBy(() -> new SkinImageSet(PHOTO, null, PHOTO))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
