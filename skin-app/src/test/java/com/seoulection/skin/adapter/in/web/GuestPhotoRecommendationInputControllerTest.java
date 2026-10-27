package com.seoulection.skin.adapter.in.web;

import com.seoulection.skin.application.service.GuestPhotoRecommendationInputService;
import com.seoulection.skin.domain.vo.CategoryScore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class GuestPhotoRecommendationInputControllerTest {

    private final GuestPhotoRecommendationInputService service = mock(GuestPhotoRecommendationInputService.class);
    private final GuestPhotoRecommendationInputController controller = new GuestPhotoRecommendationInputController(service);

    @Test
    @DisplayName("🔴 피부 타입이 없어도(모델·설문 무응답) 500 이 아니라 skin_type_code=null 로 응답한다")
    void nullSkinTypeIsAllowed() {
        var categories = List.of(new CategoryScore("pores_score", 0.4));
        when(service.resolve(null, categories, List.of(), List.of())).thenReturn(new GuestPhotoRecommendationInputService.Result(
                null, categories, categories, List.of(), List.of(), List.of(), List.of("pores_score")));

        var body = controller.input(new GuestPhotoRecommendationInputController.Input(null, categories, List.of(), List.of()));

        assertThat(body).containsEntry("skin_type_code", null).containsEntry("trusted_category_keys", List.of("pores_score"));
    }

    @Test
    @DisplayName("목록이 비었거나(null) 너무 길면 계산 전에 거절한다")
    void rejectsMissingOrOversizedLists() {
        var tooMany = Collections.nCopies(31, new CategoryScore("pores_score", 0.4));

        assertThatThrownBy(() -> controller.input(new GuestPhotoRecommendationInputController.Input(null, null, List.of(), List.of())))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> controller.input(new GuestPhotoRecommendationInputController.Input(null, tooMany, List.of(), List.of())))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(service);
    }
}
