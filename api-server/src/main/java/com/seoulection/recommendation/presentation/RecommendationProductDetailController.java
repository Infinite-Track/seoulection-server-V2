package com.seoulection.recommendation.presentation;

import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.recommendation.application.RecommendationProductDetailService;
import com.seoulection.recommendation.presentation.dto.RecommendationProductDetailResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/recommendations")
@RequiredArgsConstructor
public class RecommendationProductDetailController {

    private final RecommendationProductDetailService service;

    @GetMapping("/items/{itemId}")
    public RecommendationProductDetailResponse getDetail(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long itemId
    ) {
        return RecommendationProductDetailResponse.from(
                service.getDetail(user.userId(), itemId)
        );
    }
}
