package com.seoulection.like.adapter.in.web;

import com.seoulection.configuration.security.ApiResponseAuthenticationEntryPoint;
import com.seoulection.configuration.security.ApiResponseErrorWriter;
import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.configuration.security.JwtAuthenticationFilter;
import com.seoulection.config.SecurityConfig;
import com.seoulection.configuration.security.TokenVerifier;
import com.seoulection.like.application.dto.ProductLikeAction;
import com.seoulection.like.application.service.ProductLikeService;
import com.seoulection.like.application.dto.ProductLikeStatusResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import com.seoulection.productevent.domain.ProductEventSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.then;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProductLikeController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        ApiResponseAuthenticationEntryPoint.class, ApiResponseErrorWriter.class})
@ImportAutoConfiguration({SecurityAutoConfiguration.class, SecurityFilterAutoConfiguration.class})
class ProductLikeControllerTest {

    private static final String PRODUCT_ID = "6a4a584cd24e9523af8cda63";

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    ProductLikeService productLikeService;

    @MockitoBean
    TokenVerifier tokenVerifier;

    @Test
    @DisplayName("상품 좋아요 API는 인증이 필요하다")
    void add_requiresAuthentication() throws Exception {
        mockMvc.perform(put("/api/v1/products/{productId}/like", PRODUCT_ID))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    @Test
    @DisplayName("인증 사용자는 상품 좋아요를 멱등 등록한다")
    void add() throws Exception {
        mockMvc.perform(put("/api/v1/products/{productId}/like", PRODUCT_ID)
                        .with(authentication(authenticatedUser())))
                .andExpect(status().isNoContent());

        // 본문이 없으면 "상품 상세에서 눌렀다"로 기록된다.
        then(productLikeService).should().add(1L, PRODUCT_ID, ProductLikeAction.DEFAULT);
    }

    @Test
    @DisplayName("★ 큐레이션 화면이 보내는 소문자 source 로도 좋아요가 등록된다 — 대소문자를 구분하면 그 화면의 하트만 400 으로 조용히 깨진다")
    void add_acceptsLowerCaseSourceFromTheFrontend() throws Exception {
        mockMvc.perform(put("/api/v1/products/{productId}/like", PRODUCT_ID)
                        .with(authentication(authenticatedUser()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"recommendationItemId\":42,\"source\":\"recommendation\"}"))
                .andExpect(status().isNoContent());

        then(productLikeService).should().add(eq(1L), eq(PRODUCT_ID), argThat(request ->
                request.recommendationItemId() == 42L
                        && request.source() == ProductEventSource.RECOMMENDATION));
    }

    @Test
    @DisplayName("삭제도 소문자 source 를 받는다")
    void remove_acceptsLowerCaseSourceFromTheFrontend() throws Exception {
        mockMvc.perform(delete("/api/v1/products/{productId}/like", PRODUCT_ID)
                        .with(authentication(authenticatedUser()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"recommendationItemId\":null,\"source\":\"liked_products\"}"))
                .andExpect(status().isNoContent());

        then(productLikeService).should().remove(eq(1L), eq(PRODUCT_ID), argThat(request ->
                request.source() == ProductEventSource.LIKED_PRODUCTS));
    }

    @Test
    @DisplayName("상품 좋아요 삭제 API는 인증이 필요하다")
    void remove_requiresAuthentication() throws Exception {
        mockMvc.perform(delete("/api/v1/products/{productId}/like", PRODUCT_ID))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    @Test
    @DisplayName("인증 사용자는 상품 좋아요를 멱등 삭제한다")
    void remove() throws Exception {
        mockMvc.perform(delete("/api/v1/products/{productId}/like", PRODUCT_ID)
                        .with(authentication(authenticatedUser())))
                .andExpect(status().isNoContent());

        then(productLikeService).should().remove(1L, PRODUCT_ID, ProductLikeAction.DEFAULT);
    }

    @Test
    @DisplayName("인증 사용자의 상품 좋아요 여부를 조회한다")
    void getStatus() throws Exception {
        given(productLikeService.getStatus(1L, PRODUCT_ID))
                .willReturn(new ProductLikeStatusResult(PRODUCT_ID, true));

        mockMvc.perform(get("/api/v1/products/{productId}/like", PRODUCT_ID)
                        .with(authentication(authenticatedUser())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.product_id").value(PRODUCT_ID))
                .andExpect(jsonPath("$.liked").value(true));
    }

    private UsernamePasswordAuthenticationToken authenticatedUser() {
        AuthenticatedUser user = new AuthenticatedUser(
                1L,
                "token-id",
                Instant.now().plusSeconds(300)
        );
        return new UsernamePasswordAuthenticationToken(user, null, List.of());
    }
}
