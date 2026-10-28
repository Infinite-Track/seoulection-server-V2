package com.seoulection.demo.adapter.in.web;

import com.seoulection.demo.application.service.DemoRecommendationInputService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 데모 얼굴 추천의 입력 — recommendation-app 이 {@code POST /api/v1/products/guest-demo-recommend} 를 처리하면서 부른다.
 * 서비스 키(X-Service-Key)는 SecurityConfig 의 ServiceKeyFilter 가 {@code /internal/**} 전체에 대해 검사한다.
 *
 * <p>응답 키는 비회원 설문·사진 추천 입력과 같은 snake_case 다 — recommendation-app 이 같은 파서로 읽는다. 피부 타입은 없다(null).
 */
@RestController
@RequiredArgsConstructor
public class DemoRecommendationInputController {

    private final DemoRecommendationInputService service;

    public record Input(List<String> profileCodes) {
    }

    @PostMapping("/internal/v1/guest/demo-recommendation-input")
    public Map<String, Object> input(@RequestBody Input input) {
        if (input.profileCodes() == null || input.profileCodes().isEmpty() || input.profileCodes().size() > 20
                || input.profileCodes().stream().anyMatch(c -> c == null || c.isBlank() || c.length() > 32)) {
            throw new IllegalArgumentException("Invalid demo input.");
        }
        var result = service.resolve(input.profileCodes());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("skin_type_code", null);
        body.put("categories", result.categories());
        // 추천 앱은 recommendation_categories(경계에 맞춰 편 점수)로 순위를 매기고, categories(원점수·등급)는 화면에 그대로 돌려준다.
        body.put("recommendation_categories", result.recommendationCategories());
        body.put("avoidances", List.of());
        body.put("avoid_ingredient_groups", List.of());
        body.put("avoid_ingredient_names", List.of());
        body.put("demo_profile_codes", result.profileCodes());
        return body;
    }
}
