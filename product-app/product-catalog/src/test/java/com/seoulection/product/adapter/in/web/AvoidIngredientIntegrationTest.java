package com.seoulection.product.adapter.in.web;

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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 기피 성분(V1 #70)과 For Your Skin 의 재료(V1 #67) — 상품 쪽이 맡는 부분.
 *
 * <p>판정이 전부 SQL 에 있다(성분 이름의 소문자·완전 일치, 성분을 모르는 상품의 처리). 그래서 실제 마이그레이션 스키마 위에서 본다(#26).
 * 공유 DB 에 다른 테스트의 상품이 남아 있을 수 있어, 이 테스트만의 브랜드로 걸러서 본다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AvoidIngredientIntegrationTest {

    private static final String KEY_HEADER = "X-Service-Key";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    @Value("${app.service-api-key}")
    String serviceKey;

    private final String tag = "av" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    private final String brand = "Brand-" + tag;

    /** silicone: 실리콘 든 크림 / alcohol: 건조 알코올 든 토너 / fatty: 지방 알코올만 든 크림 / plain: 걸릴 것 없음 / unknown: 성분 데이터 없음 */
    @BeforeEach
    void seed() {
        insertProduct("silicone", "Water", "DIMETHICONE", "Niacinamide");
        insertProduct("alcohol", "Water", "Alcohol Denat.", "Niacinamide");
        insertProduct("fatty", "Water", "Cetearyl Alcohol");
        insertProduct("plain", "Water", "Niacinamide");
        insertProduct("unknown");
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("delete from product_ingredient where product_id like ?", tag + "%");
        jdbc.update("delete from products_catalog where id like ?", tag + "%");
    }

    // ── 공개 목록 필터 ─────────────────────────────────────────────────────────

    @Test
    @DisplayName("필터가 없으면 성분을 모르는 상품도 그대로 나온다")
    void list_withoutFilter_returnsEverything() throws Exception {
        assertThat(listedNames(get("/api/v1/products")))
                .containsExactlyInAnyOrder("silicone", "alcohol", "fatty", "plain", "unknown");
    }

    @Test
    @DisplayName("★ 그룹으로 피하면 그 성분이 든 상품과 <성분을 모르는 상품>이 빠진다 — 모르는 상품을 '없다'고 보장할 수 없다")
    void list_avoidGroup_excludesMatchesAndUnknowns() throws Exception {
        assertThat(listedNames(get("/api/v1/products").param("avoidGroups", "SILICONE")))
                .containsExactlyInAnyOrder("alcohol", "fatty", "plain");
    }

    @Test
    @DisplayName("★ 건조 알코올은 완전 일치다 — cetearyl alcohol(지방 알코올, 보습 성분)은 걸리지 않는다")
    void list_dryingAlcohol_doesNotCatchFattyAlcohol() throws Exception {
        assertThat(listedNames(get("/api/v1/products").param("avoidGroups", "DRYING_ALCOHOL")))
                .containsExactlyInAnyOrder("silicone", "fatty", "plain");
    }

    @Test
    @DisplayName("이름으로 고른 성분은 대소문자·공백을 맞춘 뒤 완전 일치로 비교한다. 여러 조건은 함께 걸린다")
    void list_avoidIngredientNames_andCombination() throws Exception {
        assertThat(listedNames(get("/api/v1/products").param("avoidIngredients", "  Niacinamide ")))
                .containsExactlyInAnyOrder("fatty");
        assertThat(listedNames(get("/api/v1/products")
                .param("avoidGroups", "SILICONE").param("avoidGroups", "DRYING_ALCOHOL")))
                .containsExactlyInAnyOrder("fatty", "plain");
    }

    @Test
    @DisplayName("포함 성분은 <전부> 들어 있어야 한다 — 더 고를수록 결과가 좁아진다")
    void list_includeIngredients_requiresAll() throws Exception {
        assertThat(listedNames(get("/api/v1/products").param("includeIngredients", "niacinamide")))
                .containsExactlyInAnyOrder("silicone", "alcohol", "plain");
        assertThat(listedNames(get("/api/v1/products")
                .param("includeIngredients", "niacinamide").param("includeIngredients", "dimethicone")))
                .containsExactlyInAnyOrder("silicone");
    }

    @Test
    @DisplayName("★ 기피 성분 필터를 켠 채 한 개씩 페이지를 넘겨도 빠지거나 겹치는 상품이 없다 — 세 정렬 모두")
    void list_avoidGroups_paginatesWithCursorAcrossSorts() throws Exception {
        for (String sort : new String[]{null, "price_asc", "price_desc"}) {
            assertThat(pagedNames(sort, "avoidGroups", "SILICONE", "avoidGroups", "DRYING_ALCOHOL"))
                    .as("sort=%s", sort)
                    .containsExactlyInAnyOrder("fatty", "plain")
                    .doesNotHaveDuplicates();
        }
    }

    @Test
    @DisplayName("기피와 포함을 함께 걸면 둘 다 만족하는 상품만 — 켜진 조건만 SQL 에 들어가도 조합이 같다")
    void list_avoidAndInclude_combined() throws Exception {
        assertThat(listedNames(get("/api/v1/products")
                .param("avoidGroups", "SILICONE").param("includeIngredients", "niacinamide")))
                .containsExactlyInAnyOrder("alcohol", "plain");
    }

    @Test
    @DisplayName("화면에서 온 모르는 그룹 코드는 조용히 무시하지 않고 400 으로 거부한다")
    void list_unknownGroup_is400() throws Exception {
        mockMvc.perform(get("/api/v1/products").param("avoidGroups", "NOT_A_GROUP"))
                .andExpect(status().isBadRequest());
    }

    // ── 그룹·자동완성 ────────────────────────────────────────────────────────

    @Test
    @DisplayName("그룹 목록은 공개이고, 지금 상품에 걸리는 그룹만 상품 수와 함께 내려간다")
    void groups_arePublic() throws Exception {
        String body = mockMvc.perform(get("/api/v1/products/avoid-ingredient-groups"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<String> codes = JsonPath.read(body, "$.groups[*].code");
        assertThat(codes).contains("SILICONE", "DRYING_ALCOHOL");
    }

    @Test
    @DisplayName("자동완성은 두 글자부터, 부분 일치로 후보를 준다 — 앞에서부터 맞는 이름이 먼저다")
    void suggestions() throws Exception {
        mockMvc.perform(get("/api/v1/products/avoid-ingredient-suggestions").param("q", "d"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ingredients").isEmpty());
        String body = mockMvc.perform(get("/api/v1/products/avoid-ingredient-suggestions").param("q", "dimeth"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<String> names = JsonPath.read(body, "$.ingredients");
        assertThat(names).first().isEqualTo("dimethicone");
    }

    // ── recommendation-app 이 부르는 API ─────────────────────────────────────

    @Test
    @DisplayName("★ 추천 후보는 alcohol_risk 와 avoided_ingredient_hit 을 상품별로 판정해 준다 — 설문에서 온 모르는 그룹(NONE)은 건너뛴다")
    void candidates_flagAlcoholAndAvoidedIngredients() throws Exception {
        String body = mockMvc.perform(get("/api/v1/products/recommendation-candidates")
                        .header(KEY_HEADER, serviceKey)
                        .param("avoidGroups", "SILICONE").param("avoidGroups", "NONE")
                        .param("avoidIngredients", "cetearyl alcohol"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(flags(body, "silicone")).containsExactly(0, 1);   // alcohol_risk, avoided_ingredient_hit
        assertThat(flags(body, "alcohol")).containsExactly(1, 0);
        assertThat(flags(body, "fatty")).containsExactly(0, 1);      // 이름으로 고른 성분에 걸린다
        assertThat(flags(body, "plain")).containsExactly(0, 0);
    }

    @Test
    @DisplayName("기피 성분을 보내지 않으면 avoided_ingredient_hit 은 전부 0 이다")
    void candidates_withoutAvoidance() throws Exception {
        String body = mockMvc.perform(get("/api/v1/products/recommendation-candidates").header(KEY_HEADER, serviceKey))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(flags(body, "silicone")).containsExactly(0, 0);
        assertThat(flags(body, "alcohol")).containsExactly(1, 0);
    }

    @Test
    @DisplayName("🔴 추천 후보와 For Your Skin 목록은 서비스 키 없이는 열리지 않는다")
    void internalApis_requireServiceKey() throws Exception {
        mockMvc.perform(get("/api/v1/products/recommendation-candidates")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/products/recommendation-candidates").header(KEY_HEADER, "wrong"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/internal/v1/products/catalog-items")).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("For Your Skin 목록은 기본 목록과 같은 조건으로 거르되 페이지 없이 준다")
    void catalogItems_sameConditionsAsList_unpaginated() throws Exception {
        String body = mockMvc.perform(get("/internal/v1/products/catalog-items")
                        .header(KEY_HEADER, serviceKey)
                        .param("brand", brand).param("avoidGroups", "SILICONE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.has_next").value(false))
                .andReturn().getResponse().getContentAsString();
        List<String> names = JsonPath.read(body, "$.items[*].product_name");
        assertThat(names).containsExactlyInAnyOrder("alcohol", "fatty", "plain");

        mockMvc.perform(get("/internal/v1/products/catalog-items")
                        .header(KEY_HEADER, serviceKey).param("avoidGroups", "NOT_A_GROUP"))
                .andExpect(status().isBadRequest());
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    /** size=1 로 next_cursor 를 따라가며 끝까지 모은다. params 는 이름·값 쌍이다. */
    private List<String> pagedNames(String sort, String... params) throws Exception {
        List<String> names = new java.util.ArrayList<>();
        String cursor = null;
        for (int page = 0; page < 20; page++) {
            MockHttpServletRequestBuilder request = get("/api/v1/products").param("brand", brand).param("size", "1");
            for (int i = 0; i < params.length; i += 2) {
                request.param(params[i], params[i + 1]);
            }
            if (sort != null) request.param("sort", sort);
            if (cursor != null) request.param("cursor", cursor);
            String body = mockMvc.perform(request).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            names.addAll(JsonPath.read(body, "$.items[*].product_name"));
            if (!Boolean.TRUE.equals(JsonPath.read(body, "$.has_next"))) {
                return names;
            }
            cursor = JsonPath.read(body, "$.next_cursor");
        }
        throw new AssertionError("pagination did not end: " + names);
    }

    private List<String> listedNames(MockHttpServletRequestBuilder request) throws Exception {
        String body = mockMvc.perform(request.param("brand", brand).param("size", "50"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.items[*].product_name");
    }

    private List<Integer> flags(String candidatesJson, String name) {
        List<Map<String, Object>> rows = JsonPath.read(candidatesJson, "$[?(@.product_id == '" + tag + "-" + name + "')]");
        assertThat(rows).as("candidate %s", name).hasSize(1);
        return List.of(((Number) rows.get(0).get("alcohol_risk")).intValue(),
                ((Number) rows.get(0).get("avoided_ingredient_hit")).intValue());
    }

    private void insertProduct(String name, String... ingredients) {
        String id = tag + "-" + name;
        jdbc.update("insert into products_catalog (id, name, brand, category, mention_count) values (?, ?, ?, 'Cream', 1)",
                id, name, brand);
        jdbc.update("""
                insert into products_normalized (product_id, summarized_at,
                    acne, allergen_risk, blackhead, comedogenicity_risk, dark_circle, fragrance_risk, irritancy_risk,
                    melanin, oily_intensity, pores, pregnancy_risk, red_spot, rough, sensitivity,
                    skin_type_combination, skin_type_dry, skin_type_normal, skin_type_oily, water, wrinkle)
                values (?, now(), 0,0,0,0,0,0,0, 0,0,0,0,0,0,0, 0,0,0,0,0,0)
                """, id);
        for (int i = 0; i < ingredients.length; i++) {
            // inci_name 은 비워 둔다 — 분석 전 상품은 raw_name 으로 비교돼야 한다(coalesce).
            jdbc.update("insert into product_ingredient (product_id, inci_order, raw_name) values (?, ?, ?)",
                    id, i + 1, ingredients[i]);
        }
    }
}
