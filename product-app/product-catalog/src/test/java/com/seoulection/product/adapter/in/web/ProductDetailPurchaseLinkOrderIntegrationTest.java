package com.seoulection.product.adapter.in.web;

import com.seoulection.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 상세 응답의 판매 링크 노출 규칙(V1 #63) — 활성 링크만, {@code display_order} 순으로, 최대 3개.
 *
 * <p>링크를 쓰는 쪽은 product-admin(별도 프로세스)이다. 여기서는 그쪽이 만들 수 있는 행을 직접 심고
 * <b>읽는 쪽의 계약</b>만 본다. 첫 링크가 대표 링크다 — 추천 상세가 {@code purchase_links[0]} 을 url·domain 으로 쓴다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ProductDetailPurchaseLinkOrderIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    /** 이 DB 는 다른 테스트 클래스와 공유된다 — 테스트마다 다른 상품 ID 를 쓰고 끝나면 지운다(링크는 FK cascade). */
    private final String productId = "L" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);

    @BeforeEach
    void insertProduct() {
        jdbc.update("insert into products_catalog (id, name, brand, category) values (?, ?, ?, ?)",
                productId, "link test", "Brand", "Serum");
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("delete from products_catalog where id = ?", productId);
    }

    @Test
    @DisplayName("★ 사용자 상세 응답의 purchase_links 는 노출 순서대로 최대 3개이고 숨긴 링크는 빠진다 — 순서 없는(null) 옛 행은 뒤로 간다")
    void productDetail_returnsActiveLinksInDisplayOrder() throws Exception {
        // 순서 도입 전에 들어온 활성 행(display_order null)과 숨긴 행을 직접 심는다.
        insertLink("https://legacy.example/null-order", true, null);
        insertLink("https://hidden.example/x", false, null);
        insertLink("https://second.example/2", true, 2);
        insertLink("https://first.example/1", true, 1);
        insertLink("https://legacy.example/overflow", true, null);

        mockMvc.perform(get("/api/v1/products/{id}", productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.purchase_links.length()").value(3))
                .andExpect(jsonPath("$.purchase_links[0].url").value("https://first.example/1"))
                .andExpect(jsonPath("$.purchase_links[1].url").value("https://second.example/2"))
                .andExpect(jsonPath("$.purchase_links[2].url").value("https://legacy.example/null-order"));
    }

    private void insertLink(String url, boolean active, Integer displayOrder) {
        jdbc.update("""
                insert into products_url(product_id, url, domain, region, active, display_order)
                values (?, ?, 'example', 'US', ?, ?)
                """, productId, url, active, displayOrder);
    }
}
