package com.seoulection.skin.adapter.in.web;

import com.seoulection.TestcontainersConfiguration;
import com.seoulection.configuration.security.AuthenticationHeaders;
import com.seoulection.skin.adapter.in.event.SkinAnalysisSseBroadcast;
import com.seoulection.skin.adapter.in.event.SkinAnalysisSseRegistry;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaEntity;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 회원 비동기 분석 SSE({@code GET /api/v1/skin/analysis-requests/{id}/events})가 <b>끝까지</b> 닫히는지 본다.
 *
 * <p>SseEmitter 는 핸들러가 돌아온 뒤 완료되면 <b>ASYNC 디스패치</b>로 필터체인을 한 번 더 지난다. 그때 신원이
 * 사라져 있으면 {@code anyRequest().authenticated()} 가 익명으로 거부하고, 실서버에서는 응답이 끝나지 않는다
 * (2026-10-21 EKS: skin 로그는 200 18ms, 게이트웨이는 같은 요청을 401 407초로 남겼다). 첫 디스패치만 보는
 * 테스트로는 이 문제가 보이지 않으므로, MockMvc 의 {@code asyncDispatch} 와 실제 Tomcat 둘 다로 확인한다.
 *
 * <p>운영과 같은 header 모드(게이트웨이가 붙인 신원 헤더)로 띄운다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"app.auth.mode=header", "management.server.port=0"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SkinAnalysisEventStreamTest {

    private static final long USER_ID = 4L;
    private static final String PAYLOAD = "{\"status\":\"FAILED\",\"failureReason\":\"MODEL_ERROR\"}";
    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(5);

    @Autowired MockMvc mockMvc;
    @Autowired SkinAnalysisRequestJpaRepository requests;
    @Autowired SkinAnalysisSseRegistry sse;
    @Autowired StringRedisTemplate redis;
    @Autowired ObjectMapper objectMapper;
    @LocalServerPort int port;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    @DisplayName("★ 이미 끝난 요청 — ASYNC 디스패치에서도 인증이 살아 있어 완료 본문과 함께 200 으로 닫힌다")
    void finishedRequest_asyncDispatchKeepsIdentity() throws Exception {
        String requestId = finishedRequest();

        MvcResult started = mockMvc.perform(eventsRequest(requestId))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(started))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("event:skin.analysis.completed")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(PAYLOAD)))
                // 거부되면 EntryPoint 가 이미 나간 SSE 뒤에 401 본문을 덧붙인다.
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("UNAUTHORIZED"))));
    }

    @Test
    @DisplayName("★ 진행 중인 요청 — 나중에 완료돼도 ASYNC 디스패치가 거부되지 않는다")
    void pendingRequest_completedLater_asyncDispatchKeepsIdentity() throws Exception {
        String requestId = pendingRequest();

        MvcResult started = mockMvc.perform(eventsRequest(requestId))
                .andExpect(request().asyncStarted())
                .andReturn();
        sse.complete(requestId, PAYLOAD);

        mockMvc.perform(asyncDispatch(started))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(PAYLOAD)))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("UNAUTHORIZED"))));
    }

    @Test
    @DisplayName("★ 실제 Tomcat — 이미 끝난 요청은 접속하자마자 완료 본문을 받고 연결이 닫힌다")
    void finishedRequest_realServer_closes() throws Exception {
        String requestId = finishedRequest();

        // 본문까지 끝나야 돌아온다 — 응답이 닫히지 않으면(수정 전 증상) TimeoutException 으로 실패한다.
        HttpResponse<String> response = http.sendAsync(httpEventsRequest(requestId), HttpResponse.BodyHandlers.ofString())
                .get(HTTP_TIMEOUT.toSeconds(), TimeUnit.SECONDS);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("event:skin.analysis.completed").contains(PAYLOAD);
    }

    @Test
    @DisplayName("★ 실제 Tomcat — 진행 중이던 요청이 완료되면 본문을 받고 연결이 닫힌다")
    void pendingRequest_realServer_closesAfterCompletion() throws Exception {
        String requestId = pendingRequest();

        CompletableFuture<HttpResponse<String>> future =
                http.sendAsync(httpEventsRequest(requestId), HttpResponse.BodyHandlers.ofString());
        // 연결이 레지스트리에 올라가기 전에 complete 하면 아무 일도 없다 — 응답이 올 때까지 되풀이한다.
        long deadline = System.nanoTime() + HTTP_TIMEOUT.toNanos();
        while (!future.isDone() && System.nanoTime() < deadline) {
            sse.complete(requestId, PAYLOAD);
            Thread.sleep(50);
        }
        HttpResponse<String> response = future.get(1, TimeUnit.SECONDS);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("event:skin.analysis.completed").contains(PAYLOAD);
    }

    @Test
    @DisplayName("★ 실제 Tomcat — 분석이 끝나기 전에도 헤더와 첫 줄(주석)이 바로 온다 — 게이트웨이가 헤더를 넘기게 한다")
    void pendingRequest_realServer_sendsFirstBytesImmediately() throws Exception {
        String requestId = pendingRequest();

        // 헤더가 오면 돌아온다 — 완료 전이므로 여기서 멈추면 첫 바이트를 보내지 않은 것이다.
        HttpResponse<java.io.InputStream> response = http
                .sendAsync(httpEventsRequest(requestId), HttpResponse.BodyHandlers.ofInputStream())
                .get(HTTP_TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        try (var reader = new java.io.BufferedReader(
                new java.io.InputStreamReader(response.body(), java.nio.charset.StandardCharsets.UTF_8))) {
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(reader.readLine()).isEqualTo(":connected");

            sse.complete(requestId, PAYLOAD);
            assertThat(reader.lines().toList()).contains("event:skin.analysis.completed", "data:" + PAYLOAD);
        }
    }

    @Test
    @DisplayName("★ 다른 포드가 완료 이벤트를 소비해도(Redis 방송) 이 포드에 열린 연결이 완료 본문을 받고 닫힌다")
    void completionConsumedByAnotherPod_reachesThisPodsConnection() throws Exception {
        String requestId = pendingRequest();

        CompletableFuture<HttpResponse<String>> future =
                http.sendAsync(httpEventsRequest(requestId), HttpResponse.BodyHandlers.ofString());
        // 다른 포드의 SkinAnalysisSseBroadcast 가 채널에 뿌린 것과 같은 본문 — 이 포드의 레지스트리는 직접 건드리지 않는다.
        String message = objectMapper.writeValueAsString(Map.of("requestId", requestId, "payload", PAYLOAD));
        long deadline = System.nanoTime() + HTTP_TIMEOUT.toNanos();
        while (!future.isDone() && System.nanoTime() < deadline) {
            redis.convertAndSend(SkinAnalysisSseBroadcast.CHANNEL, message);
            Thread.sleep(100);
        }
        HttpResponse<String> response = future.get(1, TimeUnit.SECONDS);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("event:skin.analysis.completed").contains(PAYLOAD);
    }

    private String finishedRequest() {
        var entity = new SkinAnalysisRequestJpaEntity(UUID.randomUUID().toString(), USER_ID, null, List.of("front"));
        entity.fail("MODEL_ERROR", PAYLOAD, Instant.now());
        return requests.save(entity).getRequestId();
    }

    private String pendingRequest() {
        var entity = new SkinAnalysisRequestJpaEntity(UUID.randomUUID().toString(), USER_ID, null, List.of("front"));
        return requests.save(entity).getRequestId();
    }

    private org.springframework.test.web.servlet.RequestBuilder eventsRequest(String requestId) {
        return get("/api/v1/skin/analysis-requests/{id}/events", requestId)
                .header(AuthenticationHeaders.USER_ID, USER_ID)
                .header(AuthenticationHeaders.TOKEN_ID, "token-1")
                .header(AuthenticationHeaders.TOKEN_EXPIRES_AT, Instant.now().plusSeconds(1800).getEpochSecond());
    }

    private HttpRequest httpEventsRequest(String requestId) {
        return HttpRequest.newBuilder(URI.create(
                        "http://127.0.0.1:" + port + "/api/v1/skin/analysis-requests/" + requestId + "/events"))
                .header("Accept", "text/event-stream")
                .header(AuthenticationHeaders.USER_ID, String.valueOf(USER_ID))
                .header(AuthenticationHeaders.TOKEN_ID, "token-1")
                .header(AuthenticationHeaders.TOKEN_EXPIRES_AT,
                        String.valueOf(Instant.now().plusSeconds(1800).getEpochSecond()))
                .GET()
                .build();
    }
}
