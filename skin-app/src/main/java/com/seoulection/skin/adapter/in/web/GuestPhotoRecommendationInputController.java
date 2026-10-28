package com.seoulection.skin.adapter.in.web;

import com.seoulection.skin.application.service.GuestPhotoRecommendationInputService;
import com.seoulection.skin.domain.vo.CategoryScore;
import com.seoulection.survey.application.dto.command.SubmitSurveyCommand;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 비회원 사진 추천의 입력 — recommendation-app 이 {@code POST /api/v1/products/guest-photo-recommend} 를 처리하면서 부른다.
 * 서비스 키(X-Service-Key)는 SecurityConfig 의 ServiceKeyFilter 가 {@code /internal/**} 전체에 대해 검사한다.
 *
 * <p>응답 키는 회원 추천 입력({@code RecommendationInputController})과 같은 snake_case 다 — recommendation-app 이 같은 파서로 읽는다.
 * 피부 타입이 없을 수 있어 null 을 담을 수 있는 맵으로 만든다({@code Map.of} 는 null 값에서 NPE).
 */
@RestController
@RequiredArgsConstructor
public class GuestPhotoRecommendationInputController {

    private final GuestPhotoRecommendationInputService service;

    public record Input(String skinTypeCode, List<CategoryScore> categories, List<String> avoidances,
                        List<SubmitSurveyCommand.AnswerInput> answers) {
    }

    @PostMapping("/internal/v1/guest/photo-recommendation-input")
    public Map<String, Object> input(@RequestBody Input input) {
        if (input.categories() == null || input.answers() == null || input.avoidances() == null
                || input.categories().size() > 30 || input.answers().size() > 100 || input.avoidances().size() > 50) {
            throw new IllegalArgumentException("Invalid guest photo input.");
        }
        var result = service.resolve(input.skinTypeCode(), input.categories(), input.avoidances(), input.answers());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("skin_type_code", result.skinTypeCode());
        body.put("categories", result.categories());
        // 추천 앱은 recommendation_categories(경계에 맞춰 편 점수)로 순위를 매기고, categories(원점수·등급)는 화면에 그대로 돌려준다.
        body.put("recommendation_categories", result.recommendationCategories());
        body.put("avoidances", result.avoidances());
        body.put("avoid_ingredient_groups", result.avoidIngredientGroups());
        body.put("avoid_ingredient_names", result.avoidIngredientNames());
        body.put("trusted_category_keys", result.trustedCategoryKeys());
        return body;
    }
}
