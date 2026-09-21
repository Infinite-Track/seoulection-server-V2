package com.seoulection.product.adapter.in.web;

import com.seoulection.configuration.security.ApiResponseAuthenticationEntryPoint;
import com.seoulection.configuration.security.ApiResponseErrorWriter;
import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.configuration.security.JwtAuthenticationFilter;
import com.seoulection.config.SecurityConfig;
import com.seoulection.configuration.security.TokenVerifier;
import com.seoulection.product.application.dto.HomeProductItemResult;
import com.seoulection.product.application.dto.HomeResult;
import com.seoulection.product.application.dto.HomeSectionResult;
import com.seoulection.product.application.dto.ProductCatalogItemResult;
import com.seoulection.product.application.service.HomeService;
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

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(HomeController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        ApiResponseAuthenticationEntryPoint.class, ApiResponseErrorWriter.class})
@ImportAutoConfiguration({SecurityAutoConfiguration.class, SecurityFilterAutoConfiguration.class})
class HomeControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    TokenVerifier tokenVerifier;

    @MockitoBean
    HomeService homeService;

    @Test
    @DisplayName("로그인 없이 홈 섹션 목록을 조회한다")
    void getHome() throws Exception {
        ProductCatalogItemResult product = product();
        given(homeService.getHome(null)).willReturn(home(product, false));

        mockMvc.perform(get("/api/v1/home"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sections[0].section_id")
                        .value("summer-care"))
                .andExpect(jsonPath("$.sections[0].title")
                        .value("Summer Skin Essentials"))
                .andExpect(jsonPath("$.sections[0].items[0].product_id")
                        .value("product-1"))
                .andExpect(jsonPath("$.sections[0].items[0].recommended")
                        .value(false));
    }

    @Test
    @DisplayName("토큰이 있으면 그 유저 기준으로 조회해 recommended 표시를 내려준다")
    void getHome_authenticated() throws Exception {
        given(tokenVerifier.verify("valid-token")).willReturn(
                new AuthenticatedUser(7L, "jti", Instant.now().plusSeconds(1800))
        );
        given(homeService.getHome(7L)).willReturn(home(product(), true));

        mockMvc.perform(get("/api/v1/home")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer valid-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sections[0].items[0].recommended")
                        .value(true));
    }

    private HomeResult home(ProductCatalogItemResult product, boolean recommended) {
        return new HomeResult(List.of(
                new HomeSectionResult(
                        "summer-care",
                        "Summer Skin Essentials",
                        List.of(new HomeProductItemResult(product, recommended))
                )
        ));
    }

    private ProductCatalogItemResult product() {
        return new ProductCatalogItemResult(
                "product-1",
                "calming sunscreen",
                "P.CALM",
                "Sunscreen",
                null,
                15L,
                BigDecimal.ZERO,
                new BigDecimal("19.99")
        );
    }
}
