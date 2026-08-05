package com.seoulection.like.presentation;

import com.seoulection.common.security.ApiResponseAccessDeniedHandler;
import com.seoulection.common.security.ApiResponseAuthenticationEntryPoint;
import com.seoulection.common.security.ApiResponseErrorWriter;
import com.seoulection.common.security.AuthenticatedUser;
import com.seoulection.common.security.UserRole;
import com.seoulection.common.security.JwtAuthenticationFilter;
import com.seoulection.common.security.SecurityConfig;
import com.seoulection.common.security.TokenVerifier;
import com.seoulection.like.application.ProductLikeService;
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
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProductLikeController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        ApiResponseAuthenticationEntryPoint.class, ApiResponseAccessDeniedHandler.class, ApiResponseErrorWriter.class})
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

        then(productLikeService).should().add(1L, PRODUCT_ID);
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

        then(productLikeService).should().remove(1L, PRODUCT_ID);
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
                Instant.now().plusSeconds(300),
                UserRole.USER
        );
        // ⚠️ authority를 비워두면 안 된다. SecurityConfig의 기본값이 hasRole("USER")라
        // 빈 목록으로는 403이 난다 — 인증은 됐는데 권한이 없는 상태가 되기 때문이다.
        return new UsernamePasswordAuthenticationToken(
                user, null, List.of(new SimpleGrantedAuthority(UserRole.USER.authority())));
    }
}
