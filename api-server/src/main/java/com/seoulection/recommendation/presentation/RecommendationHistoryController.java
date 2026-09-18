package com.seoulection.recommendation.presentation;

import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.recommendation.application.RecommendationHistoryService;
import com.seoulection.recommendation.presentation.dto.RecommendationHistoryPageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/recommendations/history")
@RequiredArgsConstructor
public class RecommendationHistoryController {

    private final RecommendationHistoryService recommendationHistoryService;

    @GetMapping
    public RecommendationHistoryPageResponse getHistory(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer size
    ) {
        return RecommendationHistoryPageResponse.from(
                recommendationHistoryService.getHistory(user.userId(), cursor, size)
        );
    }
}
