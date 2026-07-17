package com.seoulection.recommendation.presentation;

import com.seoulection.common.security.AuthenticatedUser;
import com.seoulection.recommendation.application.RecommendationFeedbackService;
import com.seoulection.recommendation.presentation.dto.RecommendationFeedbackRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/recommendations")
@RequiredArgsConstructor
public class RecommendationFeedbackController {

    private final RecommendationFeedbackService recommendationFeedbackService;

    @PutMapping("/{batchId}/feedback")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void submit(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID batchId,
            @Valid @RequestBody RecommendationFeedbackRequest request
    ) {
        recommendationFeedbackService.submit(user.userId(), batchId, request.score());
    }
}
