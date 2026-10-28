package com.seoulection.demo.adapter.in.web;

import com.seoulection.demo.application.service.DemoRecommendationInputService;
import com.seoulection.skin.domain.vo.CategoryScore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DemoRecommendationInputControllerTest {

    @Test
    @DisplayName("응답은 비회원 추천 입력과 같은 키이고 피부 타입은 null, 고른 얼굴 코드를 돌려준다")
    void bodyShape() {
        var service = mock(DemoRecommendationInputService.class);
        when(service.resolve(List.of("DEMO_ACNE"))).thenReturn(new DemoRecommendationInputService.Result(
                List.of(new CategoryScore("acne_score", 0.2, "bad")), List.of(new CategoryScore("acne_score", 0.06, "bad")),
                List.of("DEMO_ACNE")));

        var body = new DemoRecommendationInputController(service).input(new DemoRecommendationInputController.Input(List.of("DEMO_ACNE")));

        assertThat(body).containsKeys("skin_type_code", "categories", "avoidances", "avoid_ingredient_groups", "avoid_ingredient_names");
        assertThat(body.get("skin_type_code")).isNull();
        assertThat(body.get("demo_profile_codes")).isEqualTo(List.of("DEMO_ACNE"));
        assertThat(body.get("recommendation_categories")).as("추천용 점수는 따로 싣는다")
                .isEqualTo(List.of(new CategoryScore("acne_score", 0.06, "bad")));
    }

    @Test
    @DisplayName("빈 목록·20개 초과·빈 코드는 400")
    void rejectsInvalidInput() {
        var controller = new DemoRecommendationInputController(mock(DemoRecommendationInputService.class));
        assertThatThrownBy(() -> controller.input(new DemoRecommendationInputController.Input(List.of()))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.input(new DemoRecommendationInputController.Input(List.of(" ")))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.input(new DemoRecommendationInputController.Input(java.util.Collections.nCopies(21, "X")))).isInstanceOf(IllegalArgumentException.class);
    }
}
