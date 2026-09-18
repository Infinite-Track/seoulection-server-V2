package com.seoulection.product.presentation;

import com.seoulection.configuration.security.ApiResponseAuthenticationEntryPoint;
import com.seoulection.configuration.security.ApiResponseErrorWriter;
import com.seoulection.configuration.security.JwtAuthenticationFilter;
import com.seoulection.config.SecurityConfig;
import com.seoulection.configuration.security.TokenVerifier;
import com.seoulection.experiment.GuestRecommendationExperiment;
import com.seoulection.product.application.dto.ProductCatalogItemResult;
import com.seoulection.product.application.dto.ProductCatalogSliceResult;
import com.seoulection.product.application.dto.ProductRecommendResult;
import com.seoulection.product.application.dto.ProductScoreResult;
import com.seoulection.product.application.service.ProductService;
import com.seoulection.recommendation.application.RecommendationProductDetailService;
import com.seoulection.survey.application.dto.command.SubmitSurveyCommand;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProductController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        ApiResponseAuthenticationEntryPoint.class, ApiResponseErrorWriter.class})
@ImportAutoConfiguration({SecurityAutoConfiguration.class, SecurityFilterAutoConfiguration.class})
class ProductControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    TokenVerifier tokenVerifier;

    @MockitoBean
    ProductService productService;

    @MockitoBean
    RecommendationProductDetailService recommendationProductDetailService;

    @MockitoBean
    GuestRecommendationExperiment guestRecommendationExperiment;

    @Test
    @DisplayName("상품 목록과 검색은 로그인 없이 조회할 수 있다")
    void getProducts() throws Exception {
        ProductCatalogItemResult item = new ProductCatalogItemResult(
                "product-1",
                "calming serum",
                "P.CALM",
                "Serum",
                "https://image/product-1.jpg",
                25L,
                new BigDecimal("0.24000"),
                new BigDecimal("19.99")
        );
        given(productService.getProducts("calm", "P.CALM", "Serum", "price_asc", "cursor-value", 20))
                .willReturn(new ProductCatalogSliceResult(
                        List.of(item), "next-value", true
                ));

        mockMvc.perform(get("/api/v1/products")
                        .queryParam("name", "calm")
                        .queryParam("brand", "P.CALM")
                        .queryParam("category", "Serum")
                        .queryParam("sort", "price_asc")
                        .queryParam("cursor", "cursor-value")
                        .queryParam("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].product_id").value("product-1"))
                .andExpect(jsonPath("$.items[0].product_name").value("calming serum"))
                .andExpect(jsonPath("$.items[0].mention_count").value(25))
                .andExpect(jsonPath("$.items[0].ad_ratio").value(0.24))
                .andExpect(jsonPath("$.items[0].price").value(19.99))
                .andExpect(jsonPath("$.next_cursor").value("next-value"))
                .andExpect(jsonPath("$.has_next").value(true));

        then(productService).should()
                .getProducts("calm", "P.CALM", "Serum", "price_asc", "cursor-value", 20);
    }

    @Test
    @DisplayName("★ test 배정 비회원은 토큰 없이 설문 추천을 호출할 수 있다")
    void guestRecommend_testVariantIsAllowed() throws Exception {
        given(guestRecommendationExperiment.evaluate("anon-test"))
                .willReturn(new GuestRecommendationExperiment.Assignment(
                        GuestRecommendationExperiment.Variant.TEST
                ));
        given(productService.recommendForGuestSurvey(
                any(), any(), any(), any(), any(), any()
        )).willReturn(new ProductRecommendResult(
                null, "v2.1", List.of(new ProductScoreResult(
                        "product-1", "Calming Serum", "P.CALM", "Serum", "treatments", "https://image",
                        0.9, 0.8, 1.0, 0.7, 0.6, 0.5, 0.1,
                        false, List.of(), List.of("water"), List.of(), null))
        ));

        mockMvc.perform(post("/api/v1/products/guest-recommend")
                        .header("X-PostHog-Distinct-Id", "anon-test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"avoidances":["PREGNANT"],
                                 "answers":[{"questionKey":"ACNE_DIRECT","codes":["ACNE_CLEAR"]}],
                                 "limit":5,"category":"treatments"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user_id").doesNotExist())
                .andExpect(jsonPath("$.algorithm").value("v2.1"))
                .andExpect(jsonPath("$.results[0].product_id").value("product-1"))
                .andExpect(jsonPath("$.results[0].category").value("Serum"));
    }

    @Test
    @DisplayName("control로 배정된 비회원은 회원 추천으로 유도한다")
    void guestRecommend_controlVariantIsForbidden() throws Exception {
        given(guestRecommendationExperiment.evaluate(null))
                .willReturn(GuestRecommendationExperiment.Assignment.control());

        mockMvc.perform(post("/api/v1/products/guest-recommend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"avoidances":[],"answers":[],"limit":5,"category":"all"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code")
                        .value("GUEST_RECOMMENDATION_LOGIN_REQUIRED"));

        then(productService).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("비회원 설문 추천 요청을 커맨드로 정확히 옮겨 서비스에 전달한다")
    void guestRecommend_translatesRequestFieldsToService() throws Exception {
        given(guestRecommendationExperiment.evaluate("anon-test"))
                .willReturn(new GuestRecommendationExperiment.Assignment(
                        GuestRecommendationExperiment.Variant.TEST
                ));
        given(productService.recommendForGuestSurvey(
                any(), eq(List.of("PREGNANT")), any(), eq(5), isNull(), eq("treatments")
        )).willReturn(new ProductRecommendResult(null, "v2.1", List.of()));

        mockMvc.perform(post("/api/v1/products/guest-recommend")
                        .header("X-PostHog-Distinct-Id", "anon-test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"avoidances":["PREGNANT"],
                                 "answers":[{"questionKey":"ACNE_DIRECT","codes":["ACNE_CLEAR"]}],
                                 "limit":5,"category":"treatments"}"""))
                .andExpect(status().isOk());

        then(productService).should().recommendForGuestSurvey(
                any(),
                eq(List.of("PREGNANT")),
                eq(List.of(new SubmitSurveyCommand.AnswerInput("ACNE_DIRECT", List.of("ACNE_CLEAR")))),
                eq(5),
                isNull(),
                eq("treatments")
        );
    }
}
