package com.seoulection.recommendation.presentation;

import com.seoulection.common.UnauthenticatedException;
import com.seoulection.common.security.ApiResponseAccessDeniedHandler;
import com.seoulection.common.security.ApiResponseAuthenticationEntryPoint;
import com.seoulection.common.security.ApiResponseErrorWriter;
import com.seoulection.common.security.AuthenticatedUser;
import com.seoulection.common.security.UserRole;
import com.seoulection.common.security.JwtAuthenticationFilter;
import com.seoulection.common.security.SecurityConfig;
import com.seoulection.common.security.TokenVerifier;
import com.seoulection.recommendation.application.RecommendationFeedbackService;
import com.seoulection.recommendation.domain.exception.RecommendationHistoryException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RecommendationFeedbackController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        ApiResponseAuthenticationEntryPoint.class, ApiResponseAccessDeniedHandler.class, ApiResponseErrorWriter.class})
@ImportAutoConfiguration({SecurityAutoConfiguration.class, SecurityFilterAutoConfiguration.class})
class RecommendationFeedbackControllerTest {

    private static final String VALID_TOKEN = "valid-access-token";
    private static final UUID BATCH_ID =
            UUID.fromString("550e8400-e29b-41d4-a716-446655440000");

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    TokenVerifier tokenVerifier;

    @MockitoBean
    RecommendationFeedbackService service;

    @BeforeEach
    void setUp() {
        given(tokenVerifier.verify(VALID_TOKEN)).willReturn(
                new AuthenticatedUser(7L, "jti", Instant.now().plusSeconds(1800), UserRole.USER)
        );
        given(tokenVerifier.verify(org.mockito.ArgumentMatchers.argThat(
                token -> !VALID_TOKEN.equals(token)
        ))).willThrow(new UnauthenticatedException("로그인이 필요합니다."));
    }

    @Test
    @DisplayName("인증 사용자가 추천 배치에 피드백을 저장한다")
    void submit() throws Exception {
        mockMvc.perform(put("/api/v1/recommendations/{batchId}/feedback", BATCH_ID)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + VALID_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\":4.5}"))
                .andExpect(status().isNoContent());

        then(service).should().submit(7L, BATCH_ID, new BigDecimal("4.5"));
    }

    @Test
    @DisplayName("같은 추천 배치에 피드백을 다시 제출하면 충돌로 거절한다")
    void submit_alreadySubmitted() throws Exception {
        willThrow(new RecommendationHistoryException(
                RecommendationHistoryException.Reason.FEEDBACK_ALREADY_SUBMITTED,
                "이미 추천 피드백이 존재함 batchId=" + BATCH_ID
        )).given(service).submit(7L, BATCH_ID, new BigDecimal("4.5"));

        mockMvc.perform(put("/api/v1/recommendations/{batchId}/feedback", BATCH_ID)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + VALID_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\":4.5}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code")
                        .value("RECOMMENDATION_FEEDBACK_ALREADY_SUBMITTED"));
    }

    @Test
    @DisplayName("추천 피드백 점수는 0점부터 5점까지만 받는다")
    void submit_outOfRangeScore() throws Exception {
        mockMvc.perform(put("/api/v1/recommendations/{batchId}/feedback", BATCH_ID)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + VALID_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\":5.5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        then(service).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("배치 ID가 UUID 형식이 아니면 요청을 거절한다")
    void submit_invalidBatchId() throws Exception {
        mockMvc.perform(put("/api/v1/recommendations/{batchId}/feedback", "not-a-uuid")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + VALID_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\":4.5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        then(service).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("추천 피드백 저장은 인증이 필요하다")
    void submit_requiresAuthentication() throws Exception {
        mockMvc.perform(put("/api/v1/recommendations/{batchId}/feedback", BATCH_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"score\":4.5}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }
}
