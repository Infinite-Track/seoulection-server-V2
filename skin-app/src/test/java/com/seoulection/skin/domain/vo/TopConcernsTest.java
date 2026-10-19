package com.seoulection.skin.domain.vo;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TopConcernsTest {

    @Test
    @DisplayName("점수 낮은 순 3개, 동점은 SkinCategory 선언 순서")
    void lowestThreeWithEnumTieBreak() {
        var categories = List.of(
                new CategoryScore("melanin_score", 0.5),
                new CategoryScore("water_score", 0.5),
                new CategoryScore("pores_score", 0.2),
                new CategoryScore("acne_score", 0.9),
                new CategoryScore("wrinkle_score", 0.4));

        assertThat(TopConcerns.of(categories))
                .containsExactly("pores_score", "wrinkle_score", "water_score");
    }

    @Test
    @DisplayName("지표가 3개보다 적으면 있는 만큼만")
    void fewerThanThree() {
        assertThat(TopConcerns.of(List.of(new CategoryScore("pores_score", 0.2))))
                .containsExactly("pores_score");
        assertThat(TopConcerns.of(List.of())).isEmpty();
    }
}
