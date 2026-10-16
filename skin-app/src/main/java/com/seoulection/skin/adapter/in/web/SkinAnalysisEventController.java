package com.seoulection.skin.adapter.in.web;

import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.skin.adapter.in.event.SkinAnalysisSseRegistry;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/api/v1/skin/analysis-requests")
@RequiredArgsConstructor
public class SkinAnalysisEventController {

    private final SkinAnalysisRequestJpaRepository requests;
    private final SkinAnalysisSseRegistry sse;

    @GetMapping(value = "/{requestId}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter events(@PathVariable String requestId,
                             @AuthenticationPrincipal AuthenticatedUser user) {
        var request = requests.findByRequestIdAndUserId(requestId, user.userId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        SseEmitter emitter = sse.connect(requestId);
        if (!"PENDING".equals(request.getStatus()) && request.getResultPayload() != null) {
            sse.complete(requestId, request.getResultPayload());
        }
        return emitter;
    }
}
