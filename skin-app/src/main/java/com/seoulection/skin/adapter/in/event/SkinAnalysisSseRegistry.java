package com.seoulection.skin.adapter.in.event;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 이 포드에 열린 SSE 연결 목록. ⚠️ <b>포드 메모리</b>라 다른 포드의 연결은 모른다 — 완료 알림은
 * {@link SkinAnalysisSseBroadcast} 가 모든 포드에 뿌리고, 각 포드가 여기서 자기 연결을 찾아 닫는다.
 */
@Component
public class SkinAnalysisSseRegistry {

    private static final long TIMEOUT_MILLIS = Duration.ofMinutes(15).toMillis();
    private final ConcurrentHashMap<String, SseEmitter> emitters = new ConcurrentHashMap<>();

    public SseEmitter connect(String requestId) {
        SseEmitter emitter = new SseEmitter(TIMEOUT_MILLIS);
        SseEmitter previous = emitters.put(requestId, emitter);
        if (previous != null) previous.complete();
        emitter.onCompletion(() -> emitters.remove(requestId, emitter));
        emitter.onTimeout(() -> emitters.remove(requestId, emitter));
        emitter.onError(error -> emitters.remove(requestId, emitter));
        try {
            // 🔴 연결 직후 주석 한 줄을 보낸다. 게이트웨이(SCG Server WebMVC)는 하류의 첫 본문 바이트가 올 때까지
            //    응답 헤더도 넘기지 않아서, 이게 없으면 분석이 끝날 때까지 클라이언트는 연결됐는지조차 모른다
            //    (2026-10-21: curl 로 헤더조차 오지 않았다). 주석(:)은 SSE 규약상 클라이언트가 무시한다.
            emitter.send(SseEmitter.event().comment("connected"));
        } catch (IOException exception) {
            emitter.completeWithError(exception);
        }
        return emitter;
    }

    public void complete(String requestId, String payload) {
        SseEmitter emitter = emitters.remove(requestId);
        if (emitter == null) return;
        try {
            emitter.send(SseEmitter.event()
                    .name("skin.analysis.completed")
                    .id(requestId)
                    .data(payload, MediaType.APPLICATION_JSON));
            emitter.complete();
        } catch (IOException exception) {
            emitter.completeWithError(exception);
        }
    }
}
