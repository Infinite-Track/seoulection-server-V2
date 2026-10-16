package com.seoulection.skin.adapter.in.event;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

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
