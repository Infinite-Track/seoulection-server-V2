package com.seoulection.recommendation.presentation;

import com.seoulection.common.UnauthenticatedException;
import com.seoulection.common.security.ApiResponseAuthenticationEntryPoint;
import com.seoulection.common.security.ApiResponseErrorWriter;
import com.seoulection.common.security.AuthenticatedUser;
import com.seoulection.common.security.JwtAuthenticationFilter;
import com.seoulection.common.security.SecurityConfig;
import com.seoulection.common.security.TokenVerifier;
import com.seoulection.recommendation.application.RecommendationProductDetailService;
import com.seoulection.recommendation.application.dto.RecommendationProductDetailResult;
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
import java.util.UUID;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RecommendationProductDetailController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        ApiResponseAuthenticationEntryPoint.class, ApiResponseErrorWriter.class})
@ImportAutoConfiguration({SecurityAutoConfiguration.class, SecurityFilterAutoConfiguration.class})
class RecommendationProductDetailControllerTest {

    private static final String VALID_TOKEN = "valid-access-token";
    private static final UUID BATCH_ID =
            UUID.fromString("550e8400-e29b-41d4-a716-446655440000");

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    TokenVerifier tokenVerifier;

    @MockitoBean
    RecommendationProductDetailService service;

    @BeforeEach
    void setUp() {
        given(tokenVerifier.verify(VALID_TOKEN)).willReturn(
                new AuthenticatedUser(7L, "jti", Instant.now().plusSeconds(1800))
        );
        given(tokenVerifier.verify(org.mockito.ArgumentMatchers.argThat(
                token -> !VALID_TOKEN.equals(token)
        ))).willThrow(new UnauthenticatedException("Please log in."));
    }

    @Test
    @DisplayName("추천 상품 상세를 핵심 feature와 INCI 근거로 반환한다")
    void getDetail() throws Exception {
        RecommendationProductDetailResult result =
                new RecommendationProductDetailResult(
                        BATCH_ID,
                        "product-1",
                        "calming cream",
                        "brand",
                        "moisturizers",
                        "https://image",
                        new BigDecimal("19.99"),
                        "상품 설명",
                        "https://shop.example/product-1",
                        "shop.example",
                        new BigDecimal("0.920"),
                        new BigDecimal("0.080"),
                        new BigDecimal("8.00"),
                        new BigDecimal("0.9500"),
                        List.of(new RecommendationProductDetailResult.FeatureReason(
                                "water",
                                0.40,
                                0.78,
                                List.of(new RecommendationProductDetailResult.Effect(
                                        "hydration",
                                        "수분감을 채워 촉촉한 피부를 유지하도록 도와줘요.",
                                        "strong",
                                        "rct",
                                        List.of("GLYCERIN")
                                ))
                        )),
                        new RecommendationProductDetailResult.Ingredients(
                                List.of("Water", "Glycerin"),
                                List.of()
                        ),
                        List.of(),
                        List.of(),
                        null
                );
        given(service.getDetail(7L, BATCH_ID, "product-1"))
                .willReturn(result);

        mockMvc.perform(get(
                        "/api/v1/recommendations/{batchId}/products/{productId}",
                        BATCH_ID,
                        "product-1"
                ).header(HttpHeaders.AUTHORIZATION, "Bearer " + VALID_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.batch_id").value(BATCH_ID.toString()))
                .andExpect(jsonPath("$.final_score").value(0.92))
                .andExpect(jsonPath("$.url").value("https://shop.example/product-1"))
                .andExpect(jsonPath("$.domain").value("shop.example"))
                .andExpect(jsonPath("$.top_features[0].feature").value("water"))
                .andExpect(jsonPath("$.top_features[0].skin_score").value(0.4))
                .andExpect(jsonPath("$.top_features[0].effects[0].target")
                        .value("hydration"))
                .andExpect(jsonPath("$.top_features[0].effects[0].description")
                        .value("수분감을 채워 촉촉한 피부를 유지하도록 도와줘요."))
                .andExpect(jsonPath(
                        "$.top_features[0].effects[0].contributing_ingredients[0]"
                ).value("GLYCERIN"))
                .andExpect(jsonPath("$.ingredients.declared[1]")
                        .value("Glycerin"));

        then(service).should().getDetail(7L, BATCH_ID, "product-1");
    }

    @Test
    @DisplayName("추천 상품 상세는 인증이 필요하다")
    void getDetail_requiresAuthentication() throws Exception {
        mockMvc.perform(get(
                        "/api/v1/recommendations/{batchId}/products/{productId}",
                        BATCH_ID,
                        "product-1"
                ))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }
}
