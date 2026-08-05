package com.seoulection.product.presentation;

import com.seoulection.common.security.ApiResponseAccessDeniedHandler;
import com.seoulection.common.security.ApiResponseAuthenticationEntryPoint;
import com.seoulection.common.security.ApiResponseErrorWriter;
import com.seoulection.common.security.JwtAuthenticationFilter;
import com.seoulection.common.security.SecurityConfig;
import com.seoulection.common.security.TokenVerifier;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(HomeController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class,
        ApiResponseAuthenticationEntryPoint.class, ApiResponseAccessDeniedHandler.class, ApiResponseErrorWriter.class})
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
        ProductCatalogItemResult product = new ProductCatalogItemResult(
                "product-1",
                "calming sunscreen",
                "P.CALM",
                "Sunscreen",
                null,
                15L,
                BigDecimal.ZERO
        );
        given(homeService.getHome()).willReturn(new HomeResult(List.of(
                new HomeSectionResult(
                        "summer-care",
                        "Summer Skin Essentials",
                        List.of(product)
                )
        )));

        mockMvc.perform(get("/api/v1/home"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sections[0].section_id")
                        .value("summer-care"))
                .andExpect(jsonPath("$.sections[0].title")
                        .value("Summer Skin Essentials"))
                .andExpect(jsonPath("$.sections[0].items[0].product_id")
                        .value("product-1"));
    }
}
