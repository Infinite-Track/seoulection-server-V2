package com.seoulection.skin.adapter.in.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;

/**
 * 분석 완료를 <b>모든 skin 포드</b>에 알린다(Redis pub/sub).
 *
 * <p><b>왜 필요한가:</b> SSE 연결은 접속한 포드의 메모리({@link SkinAnalysisSseRegistry})에만 있고, 완료 이벤트(Kafka)는
 * 소비자 그룹 하나({@code skin})라 포드 중 <b>한 대만</b> 받는다. 포드가 2대면 대략 절반은 완료를 받은 포드에
 * 연결이 없어 알리지 못했다 — 웹이 재접속해 DB 에서 받기까지 늦어졌다.
 *
 * <p>받은 포드는 자기 연결을 바로 닫고(네트워크를 타지 않는 빠른 길), 같은 소식을 채널에 뿌린다. 모든 포드가 채널을 듣다가
 * 자기에게 그 연결이 있으면 닫는다. 자기 방송도 돌아오지만 이미 닫았으니 아무 일도 없다.
 *
 * <p>⚠️ pub/sub 은 "듣고 있던 포드에게 한 번" 전하고 끝이다(저장되지 않는다). 그래도 결과를 잃지는 않는다 — 결과는 이미
 * DB 에 커밋돼 있고, 웹이 재접속하면 컨트롤러가 끝난 요청을 바로 보낸다. 이 클래스는 <b>지연을 줄이는</b> 장치다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SkinAnalysisSseBroadcast implements MessageListener {

    /** identity·게이트웨이와 같은 Redis 를 쓸 수 있어 서비스 이름으로 구분한다. */
    public static final String CHANNEL = "seoulection:skin:analysis-completed";

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final SkinAnalysisSseRegistry sse;

    /** 채널에 싣는 본문. payload 는 프론트에 그대로 보낼 결과 JSON 문자열이다. */
    record Completed(String requestId, String payload) {
    }

    /** 완료를 이 포드와 다른 모든 포드의 SSE 연결에 알린다. */
    public void complete(String requestId, String payload) {
        sse.complete(requestId, payload);
        try {
            redis.convertAndSend(CHANNEL, objectMapper.writeValueAsString(new Completed(requestId, payload)));
        } catch (RuntimeException e) {
            // 🔴 던지지 않는다 — Kafka 소비자 안에서 불리고, 그 에러 핸들러는 무한 재시도다. 결과는 이미 저장됐으니
            //    방송 실패 때문에 같은 완료를 다시 처리하게 두면 안 된다. 다른 포드의 연결은 웹 재접속으로 받는다.
            log.warn("분석 완료 방송 실패 — 다른 포드의 SSE 연결은 재접속 때 받는다. requestId={}", requestId, e);
        }
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            Completed completed = objectMapper.readValue(
                    new String(message.getBody(), StandardCharsets.UTF_8), Completed.class);
            sse.complete(completed.requestId(), completed.payload());
        } catch (RuntimeException e) {
            log.warn("분석 완료 방송을 처리하지 못했다", e);
        }
    }
}
