package com.seoulection.product.adapter.in.web;

import com.seoulection.configuration.security.ApiResponseAuthenticationEntryPoint;
import com.seoulection.configuration.security.ApiResponseErrorWriter;
import com.seoulection.configuration.security.JwtAuthenticationFilter;
import com.seoulection.config.SecurityConfig;
import com.seoulection.configuration.security.TokenVerifier;
import com.seoulection.product.application.dto.ProductCatalogItemResult;
import com.seoulection.product.application.dto.ProductCatalogSliceResult;
import com.seoulection.product.application.service.ProductService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import com.seoulection.product.application.service.AvoidIngredientService;
import com.seoulection.product.application.port.out.AvoidIngredientRepository;
import com.seoulection.product.domain.vo.ProductIngredientFilter;
import com.seoulection.product.domain.vo.ProductPriceRange;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProductController.class)
@Import({AvoidIngredientService.class, SecurityConfig.class, JwtAuthenticationFilter.class,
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
    AvoidIngredientRepository avoidIngredientRepository;

    @Test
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
        given(productService.getProducts("calm", "P.CALM", "Serum", "price_asc", "cursor-value", 20,
                ProductIngredientFilter.NONE, ProductPriceRange.NONE))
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
                .getProducts("calm", "P.CALM", "Serum", "price_asc", "cursor-value", 20,
                        ProductIngredientFilter.NONE, ProductPriceRange.NONE);
    }

    @Test
    @DisplayName("가격 범위(minPrice·maxPrice)를 받아 서비스로 넘긴다")
    void getProducts_priceRange() throws Exception {
        ProductPriceRange range = new ProductPriceRange(new BigDecimal("10"), new BigDecimal("29.99"));
        given(productService.getProducts(null, null, "Serum", null, null, null, ProductIngredientFilter.NONE, range))
                .willReturn(new ProductCatalogSliceResult(List.of(), null, false));

        mockMvc.perform(get("/api/v1/products")
                        .queryParam("category", "Serum")
                        .queryParam("minPrice", "10")
                        .queryParam("maxPrice", "29.99"))
                .andExpect(status().isOk());

        then(productService).should()
                .getProducts(null, null, "Serum", null, null, null, ProductIngredientFilter.NONE, range);
    }

    @Test
    @DisplayName("최소 가격이 최대보다 크면 400 INVALID_PRODUCT_QUERY — 서비스를 부르지 않는다")
    void getProducts_priceRangeInverted() throws Exception {
        mockMvc.perform(get("/api/v1/products")
                        .queryParam("minPrice", "30")
                        .queryParam("maxPrice", "10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_PRODUCT_QUERY"));

        then(productService).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("가격이 숫자가 아니면 500 이 아니라 400 이다")
    void getProducts_priceNotNumber() throws Exception {
        mockMvc.perform(get("/api/v1/products").queryParam("minPrice", "cheap"))
                .andExpect(status().isBadRequest());
    }
}
