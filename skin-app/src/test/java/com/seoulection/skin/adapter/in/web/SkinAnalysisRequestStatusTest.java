package com.seoulection.skin.adapter.in.web;

import com.seoulection.TestcontainersConfiguration;
import com.seoulection.configuration.security.AuthenticationHeaders;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaEntity;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 회원 비동기 분석의 상태 조회({@code GET /api/v1/skin/analysis-requests/{id}}) — 프론트가 결과가 나올 때까지 폴링한다.
 * 운영과 같은 header 모드(게이트웨이가 붙인 신원 헤더)로 띄운다.
 */
@SpringBootTest(properties = "app.auth.mode=header")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SkinAnalysisRequestStatusTest {

    private static final long OWNER = 4L;
    private static final long OTHER = 5L;
    private static final String FAILED_PAYLOAD =
            "{\"requestId\":\"r\",\"status\":\"FAILED\",\"failureReason\":\"MODEL_ERROR\",\"report\":null}";

    @Autowired MockMvc mockMvc;
    @Autowired SkinAnalysisRequestJpaRepository requests;

    @Test
    @DisplayName("대기 중이면 202 응답과 같은 PENDING 본문을 준다")
    void pending() throws Exception {
        String requestId = save(new SkinAnalysisRequestJpaEntity(UUID.randomUUID().toString(), OWNER, null, List.of("front")));

        mockMvc.perform(statusOf(requestId, OWNER))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.requestId").value(requestId))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.report").doesNotExist());
    }

    @Test
    @DisplayName("★ 끝난 요청은 완료 때 저장한 본문을 그대로(문자열로 감싸지 않고 JSON 객체로) 준다")
    void finished() throws Exception {
        var entity = new SkinAnalysisRequestJpaEntity(UUID.randomUUID().toString(), OWNER, null, List.of("front"));
        entity.fail("MODEL_ERROR", FAILED_PAYLOAD, Instant.now());
        String requestId = save(entity);

        mockMvc.perform(statusOf(requestId, OWNER))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json(FAILED_PAYLOAD, org.springframework.test.json.JsonCompareMode.STRICT));
    }

    @Test
    @DisplayName("★ 남의 요청은 404 — 요청 id 가 있는지조차 알려주지 않는다")
    void othersRequest_isNotFound() throws Exception {
        String requestId = save(new SkinAnalysisRequestJpaEntity(UUID.randomUUID().toString(), OWNER, null, List.of("front")));

        mockMvc.perform(statusOf(requestId, OTHER)).andExpect(status().isNotFound());
        mockMvc.perform(statusOf(UUID.randomUUID().toString(), OWNER)).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("신원 헤더가 없으면 401")
    void anonymous_isUnauthorized() throws Exception {
        String requestId = save(new SkinAnalysisRequestJpaEntity(UUID.randomUUID().toString(), OWNER, null, List.of("front")));

        mockMvc.perform(get("/api/v1/skin/analysis-requests/{id}", requestId)).andExpect(status().isUnauthorized());
    }

    private String save(SkinAnalysisRequestJpaEntity entity) {
        return requests.save(entity).getRequestId();
    }

    private MockHttpServletRequestBuilder statusOf(String requestId, long userId) {
        return get("/api/v1/skin/analysis-requests/{id}", requestId)
                .header(AuthenticationHeaders.USER_ID, userId)
                .header(AuthenticationHeaders.TOKEN_ID, "token-1")
                .header(AuthenticationHeaders.TOKEN_EXPIRES_AT, Instant.now().plusSeconds(1800).getEpochSecond());
    }
}
