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
        // 본인 요청인지 먼저 본다 — 연결부터 올리면 남의 requestId 로 주인의 연결을 끊을 수 있다(connect 가 이전 연결을 닫는다).
        requests.findByRequestIdAndUserId(requestId, user.userId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        SseEmitter emitter = sse.connect(requestId);
        // 연결을 올린 <b>뒤에</b> 상태를 다시 읽는다. 첫 조회와 연결 사이에 완료되면 알림이 이 연결을 찾지 못해
        // 15분 타임아웃까지 기다리게 된다. (open-in-view=false 라 두 번째 조회도 DB 에서 새로 읽는다.)
        requests.findByRequestIdAndUserId(requestId, user.userId())
                .filter(request -> !request.isPending() && request.getResultPayload() != null)
                .ifPresent(request -> sse.complete(requestId, request.getResultPayload()));
        return emitter;
    }
}
