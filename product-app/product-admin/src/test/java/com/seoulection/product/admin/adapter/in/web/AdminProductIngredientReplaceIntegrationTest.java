package com.seoulection.product.admin.adapter.in.web;

import com.seoulection.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterEach;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 전성분 통째 교체({@code PUT .../ingredients})는 <b>전부 되거나 전부 안 된다.</b>
 *
 * <p>구현이 "전부 지우고 하나씩 넣는다"라, 트랜잭션이 없으면 중간 실패 때 기존 성분은 사라지고 새 성분은 앞부분만 남는다.
 * 같은 테이블을 사용자 상세(product-catalog)가 읽으므로 그 상태가 그대로 사용자에게 보인다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AdminProductIngredientReplaceIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    @Value("${app.service-api-key}")
    String serviceKey;

    /** product_ingredient.product_id 는 카탈로그 FK 가 아니다(검수 중인 Mongo 상품에도 단다) — 상품 행 없이 ID 만 쓴다. */
    private final String productId = "I" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);

    @AfterEach
    void cleanUp() {
        jdbc.update("delete from product_ingredient where product_id = ?", productId);
    }

    @Test
    @DisplayName("성분 목록을 통째로 바꾸면 순서대로 1부터 다시 매겨진다")
    void replace_rewritesAllRowsInOrder() throws Exception {
        replace("[\"Water\",\"Glycerin\"]").andExpect(status().isOk());
        replace("[\"Aqua\",\"Niacinamide\",\"Glycerin\"]").andExpect(status().isOk());

        assertThat(rawNamesInOrder()).containsExactly("Aqua", "Niacinamide", "Glycerin");
    }

    @Test
    @DisplayName("★ 중간에 실패하면 기존 성분이 그대로 남는다 — 절반만 바뀐 상태가 커밋되지 않는다")
    void replace_failureMidway_keepsPreviousRows() throws Exception {
        replace("[\"Water\",\"Glycerin\"]").andExpect(status().isOk());

        // 두 번째 원문이 raw_name varchar(300) 을 넘는다 → 첫 행을 넣은 뒤 두 번째 INSERT 에서 실패한다.
        String tooLong = "x".repeat(400);
        replace("[\"Aqua\",\"" + tooLong + "\"]").andExpect(status().is5xxServerError());

        assertThat(rawNamesInOrder()).containsExactly("Water", "Glycerin");
    }

    private org.springframework.test.web.servlet.ResultActions replace(String ingredientsJson) throws Exception {
        return mockMvc.perform(put("/internal/admin/v1/products/{id}/ingredients", productId)
                .header("X-Service-Key", serviceKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"ingredients\":" + ingredientsJson + ",\"source\":\"ADMIN\"}"));
    }

    private List<String> rawNamesInOrder() {
        return jdbc.queryForList(
                "select raw_name from product_ingredient where product_id = ? order by inci_order",
                String.class, productId);
    }
}
