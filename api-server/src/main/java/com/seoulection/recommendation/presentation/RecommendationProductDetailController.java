package com.seoulection.recommendation.presentation;

import com.seoulection.common.security.AuthenticatedUser;
import com.seoulection.recommendation.application.RecommendationProductDetailService;
import com.seoulection.recommendation.presentation.dto.RecommendationProductDetailResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/recommendations")
@RequiredArgsConstructor
public class RecommendationProductDetailController {

    private final RecommendationProductDetailService service;

    @GetMapping("/{batchId}/products/{productId}")
    public RecommendationProductDetailResponse getDetail(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID batchId,
            @PathVariable String productId
    ) {
        return RecommendationProductDetailResponse.from(
                service.getDetail(user.userId(), batchId, productId)
        );
    }
}
