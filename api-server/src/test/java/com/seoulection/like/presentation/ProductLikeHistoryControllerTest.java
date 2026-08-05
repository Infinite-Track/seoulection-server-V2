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
import com.seoulection.like.application.dto.ProductLikeHistoryItemResult;
import com.seoulection.like.application.dto.ProductLikeHistorySliceResult;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProductLikeHistoryController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        ApiResponseAuthenticationEntryPoint.class, ApiResponseAccessDeniedHandler.class, ApiResponseErrorWriter.class})
@ImportAutoConfiguration({SecurityAutoConfiguration.class, SecurityFilterAutoConfiguration.class})
class ProductLikeHistoryControllerTest {

    private static final String PRODUCT_ID = "70711f25766cca221fe02fbe";

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    ProductLikeService productLikeService;

    @MockitoBean
    TokenVerifier tokenVerifier;

    @Test
    @DisplayName("좋아요 이력 조회는 인증이 필요하다")
    void requiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/product-likes"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    @Test
    @DisplayName("인증 사용자의 좋아요 상품 카탈로그를 조회한다")
    void getHistory() throws Exception {
        Instant likedAt = Instant.parse("2026-07-19T10:00:00Z");
        given(productLikeService.getHistory(1L, "cursor", 10))
                .willReturn(new ProductLikeHistorySliceResult(
                        List.of(new ProductLikeHistoryItemResult(
                                PRODUCT_ID,
                                "cica sleeping mask",
                                "VT",
                                "Sleeping Mask",
                                null,
                                0L,
                                BigDecimal.ZERO,
                                likedAt
                        )),
                        "next-cursor",
                        true
                ));

        mockMvc.perform(get("/api/v1/product-likes")
                        .param("cursor", "cursor")
                        .param("size", "10")
                        .with(authentication(authenticatedUser())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].product_id").value(PRODUCT_ID))
                .andExpect(jsonPath("$.items[0].product_name").value("cica sleeping mask"))
                .andExpect(jsonPath("$.items[0].brand").value("VT"))
                .andExpect(jsonPath("$.items[0].liked_at").value(likedAt.toString()))
                .andExpect(jsonPath("$.next_cursor").value("next-cursor"))
                .andExpect(jsonPath("$.has_next").value(true));

        then(productLikeService).should().getHistory(1L, "cursor", 10);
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
