package com.seoulection.product.admin.adapter.in.web;

import com.jayway.jsonpath.JsonPath;
import com.seoulection.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 판매 링크 규칙(V1 #63) — 활성 링크는 상품당 최대 3개, display_order 는 1부터 빈틈 없이.
 *
 * <p>{@code @SpringBootTest} 인 이유: 규칙이 SQL 에 있고, 마이그레이션(V18 의 {@code display_order})이
 * 실제로 적용된 스키마 위에서 돌아야 한다(#26). 이 모듈은 JPA 가 없어 기동 시 스키마 검사가 없으므로
 * <b>이 테스트가 SQL 과 스키마가 맞는지의 유일한 검증</b>이다 — 스키마는 product-catalog 의 마이그레이션을 그대로 쓴다.
 * 사용자 상세 응답의 노출 순서는 product-catalog 의 {@code ProductDetailPurchaseLinkOrderIntegrationTest} 가 본다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AdminProductPurchaseLinkIntegrationTest {

    private static final String KEY_HEADER = "X-Service-Key";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    @Value("${app.service-api-key}")
    String serviceKey;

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
    @DisplayName("★ 링크는 추가한 순서대로 1·2·3 이 매겨지고, 네 번째부터는 숨긴 상태로 저장된다")
    void add_numbersUpToThree_thenStoresHidden() throws Exception {
        assertThat(displayOrderOf(add("https://a.example/1"))).isEqualTo(1);
        assertThat(displayOrderOf(add("https://b.example/2"))).isEqualTo(2);
        assertThat(displayOrderOf(add("https://c.example/3"))).isEqualTo(3);

        long fourth = add("https://d.example/4");

        assertThat(isActive(fourth)).isFalse();
        assertThat(displayOrderOf(fourth)).isNull();
        assertThat(activeUrlsInOrder()).containsExactly(
                "https://a.example/1", "https://b.example/2", "https://c.example/3");
    }

    @Test
    @DisplayName("★ 3개가 노출 중이면 숨긴 링크를 켤 수 없다(409) — 하나를 숨기면 빈틈이 메워지고 켠 링크는 맨 뒤에 붙는다")
    void activate_isRejectedAtLimit_andHidingCompactsOrder() throws Exception {
        long first = add("https://a.example/1");
        add("https://b.example/2");
        add("https://c.example/3");
        long fourth = add("https://d.example/4");

        mockMvc.perform(patch(base() + "/{id}/active", fourth).param("active", "true").header(KEY_HEADER, serviceKey))
                .andExpect(status().isConflict());

        mockMvc.perform(patch(base() + "/{id}/active", first).param("active", "false").header(KEY_HEADER, serviceKey))
                .andExpect(status().isOk());
        assertThat(displayOrderOf(first)).isNull();
        assertThat(activeUrlsInOrder()).containsExactly("https://b.example/2", "https://c.example/3");
        assertThat(activeDisplayOrders()).containsExactly(1, 2);

        mockMvc.perform(patch(base() + "/{id}/active", fourth).param("active", "true").header(KEY_HEADER, serviceKey))
                .andExpect(status().isOk());
        assertThat(activeUrlsInOrder()).containsExactly(
                "https://b.example/2", "https://c.example/3", "https://d.example/4");
        assertThat(activeDisplayOrders()).containsExactly(1, 2, 3);
    }

    @Test
    @DisplayName("순서를 한 칸 옮기면 이웃과 자리를 바꾸고, 끝에서 더 밀어도 그대로다")
    void move_swapsWithNeighbour() throws Exception {
        add("https://a.example/1");
        add("https://b.example/2");
        long third = add("https://c.example/3");

        mockMvc.perform(patch(base() + "/{id}/order", third).param("direction", "-1").header(KEY_HEADER, serviceKey))
                .andExpect(status().isOk());
        assertThat(activeUrlsInOrder()).containsExactly(
                "https://a.example/1", "https://c.example/3", "https://b.example/2");

        mockMvc.perform(patch(base() + "/{id}/order", third).param("direction", "-1").header(KEY_HEADER, serviceKey))
                .andExpect(status().isOk());
        mockMvc.perform(patch(base() + "/{id}/order", third).param("direction", "-1").header(KEY_HEADER, serviceKey))
                .andExpect(status().isOk());
        assertThat(activeUrlsInOrder()).containsExactly(
                "https://c.example/3", "https://a.example/1", "https://b.example/2");
        assertThat(activeDisplayOrders()).containsExactly(1, 2, 3);

        mockMvc.perform(patch(base() + "/{id}/order", third).param("direction", "2").header(KEY_HEADER, serviceKey))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("링크를 지우면 남은 활성 링크의 순서가 다시 1부터 매겨진다")
    void delete_compactsOrder() throws Exception {
        long first = add("https://a.example/1");
        add("https://b.example/2");

        mockMvc.perform(delete(base() + "/{id}", first).header(KEY_HEADER, serviceKey))
                .andExpect(status().isNoContent());

        assertThat(activeUrlsInOrder()).containsExactly("https://b.example/2");
        assertThat(activeDisplayOrders()).containsExactly(1);
        mockMvc.perform(delete(base() + "/{id}", first).header(KEY_HEADER, serviceKey))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("없는 상품에는 링크를 달 수 없다(404)")
    void add_unknownProduct_is404() throws Exception {
        mockMvc.perform(post("/internal/admin/v1/products/{id}/purchase-links", "no-such-product")
                        .header(KEY_HEADER, serviceKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://a.example/1\"}"))
                .andExpect(status().isNotFound());
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private String base() {
        return "/internal/admin/v1/products/" + productId + "/purchase-links";
    }

    private long add(String url) throws Exception {
        String body = mockMvc.perform(post(base())
                        .header(KEY_HEADER, serviceKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"" + url + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private Integer displayOrderOf(long linkId) {
        return jdbc.queryForObject("select display_order from products_url where id = ?", Integer.class, linkId);
    }

    private boolean isActive(long linkId) {
        return Boolean.TRUE.equals(
                jdbc.queryForObject("select active from products_url where id = ?", Boolean.class, linkId));
    }

    private List<String> activeUrlsInOrder() {
        return jdbc.queryForList(
                "select url from products_url where product_id = ? and active = true order by display_order",
                String.class, productId);
    }

    private List<Integer> activeDisplayOrders() {
        return jdbc.queryForList(
                "select display_order from products_url where product_id = ? and active = true order by display_order",
                Integer.class, productId);
    }
}
