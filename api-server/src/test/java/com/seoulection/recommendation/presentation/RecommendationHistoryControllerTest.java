package com.seoulection.recommendation.presentation;

import com.seoulection.configuration.security.UnauthenticatedException;
import com.seoulection.configuration.security.ApiResponseAuthenticationEntryPoint;
import com.seoulection.configuration.security.ApiResponseErrorWriter;
import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.configuration.security.JwtAuthenticationFilter;
import com.seoulection.config.SecurityConfig;
import com.seoulection.configuration.security.TokenVerifier;
import com.seoulection.recommendation.application.RecommendationHistoryService;
import com.seoulection.recommendation.application.dto.RecommendationHistoryItemResult;
import com.seoulection.recommendation.application.dto.RecommendationHistoryPageResult;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RecommendationHistoryController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        ApiResponseAuthenticationEntryPoint.class, ApiResponseErrorWriter.class})
@ImportAutoConfiguration({SecurityAutoConfiguration.class, SecurityFilterAutoConfiguration.class})
class RecommendationHistoryControllerTest {

    private static final String VALID_TOKEN = "valid-access-token";

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    TokenVerifier tokenVerifier;

    @MockitoBean
    RecommendationHistoryService service;

    @BeforeEach
    void setUp() {
        given(tokenVerifier.verify(VALID_TOKEN)).willReturn(
                new AuthenticatedUser(7L, "jti", Instant.now().plusSeconds(1800))
        );
        given(tokenVerifier.verify(org.mockito.ArgumentMatchers.argThat(
                token -> !VALID_TOKEN.equals(token)
        ))).willThrow(new UnauthenticatedException("로그인이 필요합니다."));
    }

    @Test
    @DisplayName("인증 사용자의 추천 이력을 item 단위 커서 페이지로 반환한다")
    void getHistory() throws Exception {
        RecommendationHistoryItemResult item = new RecommendationHistoryItemResult(
                30L, 11L, "v1", Instant.parse("2026-07-17T03:00:00Z"),
                "product-1", 1, "calming serum", "P.CALM", "Serum",
                "https://image", 10L, new BigDecimal("0.1"), new BigDecimal("0.288"),
                new BigDecimal("0.036"), List.of("water", "pores"),
                Map.of("match_score", 0.205)
        );
        given(service.getHistory(7L, "cursor-value", 20))
                .willReturn(new RecommendationHistoryPageResult(
                        List.of(item), "next-value", true
                ));

        mockMvc.perform(get("/api/v1/recommendations/history")
                        .queryParam("cursor", "cursor-value")
                        .queryParam("size", "20")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + VALID_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].recommendation_item_id")
                        .value(30))
                .andExpect(jsonPath("$.items[0].product_name")
                        .value("calming serum"))
                .andExpect(jsonPath("$.items[0].mention_count").value(10))
                .andExpect(jsonPath("$.items[0].ad_ratio").value(0.1))
                .andExpect(jsonPath("$.items[0].matched_features[0]")
                        .value("water"))
                .andExpect(jsonPath("$.items[0].score_detail.match_score")
                        .value(0.205))
                .andExpect(jsonPath("$.next_cursor").value("next-value"))
                .andExpect(jsonPath("$.has_next").value(true));

        then(service).should().getHistory(7L, "cursor-value", 20);
    }

    @Test
    @DisplayName("추천 이력 조회는 인증이 필요하다")
    void getHistory_requiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/recommendations/history"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }
}
