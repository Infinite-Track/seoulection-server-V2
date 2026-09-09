package com.seoulection.product.presentation.dto.response;

import com.seoulection.product.application.dto.ProductDetailResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import com.seoulection.product.application.dto.PurchaseLinkResult;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class ProductDetailResponseTest {

    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    @Test
    @DisplayName("상품 상세 응답에 카탈로그와 URL 필드를 포함한다")
    void serialize() {
        ProductDetailResult result = new ProductDetailResult(
                "product-1",
                "calming serum",
                "P.CALM",
                "Serum",
                "https://image/product-1.jpg",
                25L,
                new BigDecimal("0.24000"),
                new BigDecimal("19.99"),
                "상품 상세 설명",
                List.of(new PurchaseLinkResult("https://shop.example/products/1", "shop.example", "US"))
        );

        JsonNode json = objectMapper.valueToTree(ProductDetailResponse.from(result));

        assertThat(json.get("product_id").stringValue()).isEqualTo("product-1");
        assertThat(json.get("mention_count").longValue()).isEqualTo(25L);
        assertThat(json.get("ad_ratio").decimalValue()).isEqualByComparingTo("0.24000");
        assertThat(json.get("price").decimalValue()).isEqualByComparingTo("19.99");
        assertThat(json.get("content").stringValue()).isEqualTo("상품 상세 설명");
        assertThat(json.get("purchase_links").get(0).get("url").stringValue())
                .isEqualTo("https://shop.example/products/1");
        assertThat(json.get("purchase_links").get(0).get("domain").stringValue()).isEqualTo("shop.example");
    }
}
