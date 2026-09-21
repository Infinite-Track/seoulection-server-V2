package com.seoulection.product.adapter.in.web;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import com.seoulection.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import javax.sql.DataSource;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 신규 상품 피드 내부 API — {@code GET /internal/v1/products/created-after}.
 * 계약: {@code specs/006-gateway-msa-split/contracts/notification-feeds.md}.
 *
 * <p>{@code @SpringBootTest} 인 이유: ① 보안 경계(토큰 없이 200)는 슬라이스로 물으면 답이 신뢰할 수 없고(#11),
 * ② 마이그레이션(V12 의 {@code created_at})이 실제로 적용된 스키마 위에서 돌아야 한다(#26).
 *
 * <p>격리: 이 DB 는 다른 테스트 클래스와 공유되고 커밋된 행이 남을 수 있다. 그래서 ① 행마다 이 테스트 전용 태그를
 * 붙여 끝나면 지우고, ② 시각은 다른 테스트가 쓸 일이 없는 먼 미래({@link #BASE})에 둔다 — 다른 테스트가 넣는
 * 카탈로그 행은 {@code created_at} 이 null 이거나 현재 근처라 이 구간에 걸리지 않는다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class NewProductFeedIntegrationTest {

    private static final String PATH = "/internal/v1/products/created-after";
    private static final String KEY_HEADER = "X-Service-Key";

    /** 모든 시나리오의 since. 마이크로초까지 넣어 DB·JSON 왕복에서 정밀도가 보존되는지도 같이 본다. */
    private static final Instant BASE = Instant.parse("2031-01-01T00:00:00.123456Z");
    private static final Instant T1 = BASE.plus(Duration.ofHours(1));
    private static final Instant T2 = BASE.plus(Duration.ofHours(2));

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    /** 내부 API 서비스 키 — build.gradle.kts 가 환경변수로 주입한 값을 그대로 읽는다(값을 두 곳에 적지 않는다). */
    @Value("${app.service-api-key}")
    String serviceKey;

    @Autowired
    DataSource dataSource;

    /** JUnit 은 테스트 메서드마다 인스턴스를 새로 만든다 → 테스트마다 다른 태그. */
    private final String tag = "N" + UUID.randomUUID().toString().replace("-", "").substring(0, 7);

    @AfterEach
    void cleanUp() {
        jdbc.update("delete from products_catalog where id like ?", tag + "%");
    }

    // ── ① created_at null ─────────────────────────────────────────────────────

    @Test
    @DisplayName("★ created_at 이 null 인 행(발행 시각 모름)은 어떤 since 로도 나오지 않는다")
    void nullCreatedAt_isNeverNew() throws Exception {
        insertCatalog(tag + "-null", "ASIN-NULL", "unknown time", null);
        insertCatalog(tag + "-v", "ASIN-V", "known time", T1);

        Feed page = feed(BASE, 20);
        assertThat(page.productIds()).containsExactly(tag + "-v");
        assertThat(page.totalCount()).isEqualTo(1);

        // 가장 이른 since 로 물어도 null 은 새 상품이 아니다 — 로컬 CSV 시드·파이프라인 변경 전 적재분이 여기 해당한다.
        assertThat(feed(Instant.EPOCH, 100).productIds()).doesNotContain(tag + "-null");
    }

    // ── ② since 이후만, 정렬 created_at → id ────────────────────────────────────────

    @Test
    @DisplayName("★ since 초과만 나오고(같은 시각은 제외) created_at → id 순으로 정렬된다")
    void onlyStrictlyAfterSince_orderedByCreatedAtThenId() throws Exception {
        // 삽입 순서를 섞는다 — 정렬이 삽입 순서가 아니라 (created_at, id) 인지 보려고.
        insertCatalog(tag + "-b", "ASIN-B", "second at T2", T2);
        insertCatalog(tag + "-d", "ASIN-D", "exactly since", BASE);
        insertCatalog(tag + "-a", "ASIN-A", "first at T2", T2);
        insertCatalog(tag + "-e", "ASIN-E", "before since", BASE.minus(Duration.ofHours(1)));
        insertCatalog(tag + "-c", "ASIN-C", "at T1", T1, "P.CALM");

        Feed page = feed(BASE, 20);

        assertThat(page.productIds()).containsExactly(tag + "-c", tag + "-a", tag + "-b");
        assertThat(page.totalCount()).isEqualTo(3);
        assertThat(page.until()).isEqualTo(T2);

        Feed.Item c = page.items().getFirst();
        assertThat(c.asin()).isEqualTo("ASIN-C");
        assertThat(c.name()).isEqualTo("at T1");
        assertThat(c.brand()).isEqualTo("P.CALM");
        assertThat(c.createdAt()).isEqualTo(T1);
    }

    // ── ③ 같은 created_at 이 limit 보다 많을 때 ──────────────────────────────────────

    @Test
    @DisplayName("★ 같은 created_at 행이 limit 보다 많아도 items 는 limit 개, totalCount 는 전체, until 은 전체 max — 초과분이 건너뛰어지지 않는다")
    void sameCreatedAtBeyondLimit_totalCountAndUntilCoverAll() throws Exception {
        for (String n : List.of("4", "2", "1", "3")) {
            insertCatalog(tag + "-" + n, "ASIN-" + n, "batch " + n, T1); // 한 번의 발행 — 같은 시각
        }
        insertCatalog(tag + "-5", "ASIN-5", "later", T2);

        Feed page = feed(BASE, 3);

        assertThat(page.items()).hasSize(3);
        assertThat(page.productIds()).containsExactly(tag + "-1", tag + "-2", tag + "-3");
        assertThat(page.totalCount()).isEqualTo(5);
        // items 만 보면 max 는 T1 이다. 그걸로 전진하면 T1 의 4번째 행(> T1 이 아니다)과 T2 행을 알리지 않은 채 지나간다.
        assertThat(page.until()).isEqualTo(T2);

        // until 로 전진하면 남는 게 없다 — 소비자는 totalCount(5)로 이미 전부 알렸다.
        assertThat(feed(page.until(), 3).totalCount()).isZero();
    }

    @Test
    @DisplayName("limit 을 생략하면 20개 — totalCount 는 여전히 전체")
    void defaultLimitIs20() throws Exception {
        for (int i = 1; i <= 21; i++) {
            String n = String.format("%02d", i);
            insertCatalog(tag + "-" + n, "ASIN-" + n, "item " + n, T1);
        }

        Feed page = feed(BASE, null);

        assertThat(page.items()).hasSize(20);
        assertThat(page.totalCount()).isEqualTo(21);
    }

    // ── ④ 매칭 0건 ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("★ 매칭이 0건이면 totalCount 0·items 빈 배열·until 은 받은 since 그대로(정밀도 포함)")
    void noMatches_untilEchoesSince() throws Exception {
        insertCatalog(tag + "-old", "ASIN-OLD", "before since", T1);
        Instant since = T2.plusNanos(654_321_000);

        Feed page = feed(since, 20);

        assertThat(page.totalCount()).isZero();
        assertThat(page.items()).isEmpty();
        assertThat(page.until()).isEqualTo(since);
    }

    // ── 마이그레이션 ────────────────────────────────────────────────────────────

    @Test
    @DisplayName("V12 는 같은 DB 에 두 번 적용해도 된다(#26)")
    void migrationIsIdempotent() {
        // Flyway 가 이미 한 번 적용한 DB 에 실제 파일을 그대로 두 번 더 적용한다 — 사본을 테스트하지 않기 위해서다.
        ResourceDatabasePopulator v12 =
                new ResourceDatabasePopulator(new ClassPathResource("db/migration/V12__products_catalog_created_at.sql"));
        v12.execute(dataSource);
        v12.execute(dataSource);

        assertThat(jdbc.queryForObject("""
                select is_nullable from information_schema.columns
                where table_name = 'products_catalog' and column_name = 'created_at'
                """, String.class))
                .as("기본값 없는 nullable 이어야 한다 — not null·default now() 면 발행 시각 모르는 행이 새 상품이 된다")
                .isEqualTo("YES");
        assertThat(jdbc.queryForObject("""
                select column_default from information_schema.columns
                where table_name = 'products_catalog' and column_name = 'created_at'
                """, String.class))
                .isNull();
    }

    // ── ⑤ 파라미터 오류 → 400 ─────────────────────────────────────────────────────

    @Test
    @DisplayName("★ 파라미터 오류는 400 — since 누락·형식 오류, limit ≤ 0·100 초과·숫자 아님 (500 으로 새지 않는다)")
    void invalidParameters_are400() throws Exception {
        String since = BASE.toString();
        mockMvc.perform(get(PATH).header(KEY_HEADER, serviceKey).param("limit", "10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_PRODUCT_QUERY"));
        mockMvc.perform(get(PATH).header(KEY_HEADER, serviceKey).param("since", ""))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get(PATH).header(KEY_HEADER, serviceKey).param("since", "yesterday"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_PRODUCT_QUERY"));
        mockMvc.perform(get(PATH).header(KEY_HEADER, serviceKey).param("since", "2026-09-11"))
                .andExpect(status().isBadRequest());

        for (String badLimit : List.of("0", "-1", "101")) {
            mockMvc.perform(get(PATH).header(KEY_HEADER, serviceKey).param("since", since).param("limit", badLimit))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.code").value("INVALID_PRODUCT_QUERY"));
        }
        mockMvc.perform(get(PATH).header(KEY_HEADER, serviceKey).param("since", since).param("limit", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));

        // 경계값은 통과한다.
        mockMvc.perform(get(PATH).header(KEY_HEADER, serviceKey).param("since", since).param("limit", "1"))
                .andExpect(status().isOk());
        mockMvc.perform(get(PATH).header(KEY_HEADER, serviceKey).param("since", since).param("limit", "100"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("since 는 오프셋 표기도 받는다(같은 순간으로 해석)")
    void sinceWithOffset_isAccepted() throws Exception {
        insertCatalog(tag + "-x", "ASIN-X", "at T1", T1);
        // BASE(2031-01-01T00:00:00.123456Z) 와 같은 순간을 +09:00 로 적는다.
        String sameInstantInKst = BASE.atOffset(ZoneOffset.ofHours(9)).toString();

        mockMvc.perform(get(PATH).header(KEY_HEADER, serviceKey).param("since", sameInstantInKst))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.productId == '" + tag + "-x')]").isNotEmpty());
    }

    // ── ⑥ 보안 경계 ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("★ 서비스 키로 200(사용자 토큰 불필요)이고 ApiResponse 로 감싸지 않는다")
    void serviceKeyGrantsAccess_withoutUserToken() throws Exception {
        insertCatalog(tag + "-s", "ASIN-S", "security", T1);

        mockMvc.perform(get(PATH).header(KEY_HEADER, serviceKey).param("since", BASE.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCount").isNumber())
                .andExpect(jsonPath("$.until").isString())
                .andExpect(jsonPath("$.items[0].productId").isString())
                .andExpect(jsonPath("$.items[0].createdAt").isString())
                .andExpect(jsonPath("$.items[0].firstSeenAt").doesNotExist())
                .andExpect(jsonPath("$.success").doesNotExist())
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    @DisplayName("🔴 두 겹이다 — 키가 없거나 틀리면 내부 경로 전부 403, 키가 있어도 열린 건 이 경로의 GET 하나뿐(나머지 401)")
    void internalApi_isGuardedTwice() throws Exception {
        // ① 서비스 키 필터: 키가 없거나 틀리면 경로·메서드와 무관하게 컨트롤러 전에 403.
        mockMvc.perform(get(PATH).param("since", BASE.toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("ACCESS_DENIED"));
        mockMvc.perform(get(PATH).header(KEY_HEADER, "wrong-key").param("since", BASE.toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/internal/admin/v1/property-definitions"))
                .andExpect(status().isForbidden());

        // ② 보안 설정의 좁은 허용 목록(#11: "열리면 안 되는 게 열렸나"를 본다): 키가 맞아도 목록 밖은 401.
        mockMvc.perform(get("/internal/v1/products/other").header(KEY_HEADER, serviceKey))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(PATH).header(KEY_HEADER, serviceKey).param("since", BASE.toString()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("🔴 어드민 내부 API 는 이 서비스에 없다 — 키가 있어도 열리지 않는다(product-admin 의 몫)")
    void adminInternalApi_isNotServedHere() throws Exception {
        // 키가 없으면 관문(ServiceKeyFilter)에서 403.
        mockMvc.perform(get("/internal/admin/v1/property-definitions"))
                .andExpect(status().isForbidden());
        // 키가 있어도 이 서비스의 SecurityConfig 는 /internal/admin/** 을 열지 않는다 → 보호가 기본값이라 401.
        // 2026-09-18 에 어드민 쓰기 API 를 product-admin(별도 프로세스)으로 떼어 냈다. 여기서 200 이 나오면
        // 어드민 코드가 사용자 조회 프로세스로 다시 들어온 것이다.
        mockMvc.perform(get("/internal/admin/v1/property-definitions").header(KEY_HEADER, serviceKey))
                .andExpect(status().isUnauthorized());
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private void insertCatalog(String id, String asin, String name, Instant createdAt) {
        insertCatalog(id, asin, name, createdAt, "Brand");
    }

    private void insertCatalog(String id, String asin, String name, Instant createdAt, String brand) {
        if (createdAt == null) {
            // 컬럼을 아예 빼고 넣는다 — 기본값이 없으면 null 이 된다(로컬 CSV 시드가 이렇게 넣는다).
            jdbc.update("insert into products_catalog (id, asin, name, brand) values (?, ?, ?, ?)",
                    id, asin, name, brand);
            return;
        }
        jdbc.update("insert into products_catalog (id, asin, name, brand, created_at) values (?, ?, ?, ?, ?)",
                id, asin, name, brand, createdAt.atOffset(ZoneOffset.UTC));
    }

    private Feed feed(Instant since, Integer limit) throws Exception {
        MockHttpServletRequestBuilder request = get(PATH).header(KEY_HEADER, serviceKey).param("since", since.toString());
        if (limit != null) {
            request.param("limit", String.valueOf(limit));
        }
        String body = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return Feed.parse(body);
    }

    /** 응답을 소비자 입장에서 읽는다 — 서버 DTO 를 재사용하지 않아 필드명이 계약대로인지도 같이 본다. */
    private record Feed(long totalCount, Instant until, List<Item> items) {

        record Item(String productId, String asin, String name, String brand, Instant createdAt) {
        }

        static Feed parse(String json) {
            DocumentContext doc = JsonPath.parse(json);
            List<Map<String, Object>> rawItems = doc.read("$.items");
            List<Item> items = rawItems.stream()
                    .map(m -> new Item(
                            (String) m.get("productId"),
                            (String) m.get("asin"),
                            (String) m.get("name"),
                            (String) m.get("brand"),
                            Instant.parse((String) m.get("createdAt"))))
                    .toList();
            return new Feed(
                    doc.read("$.totalCount", Long.class),
                    Instant.parse(doc.read("$.until", String.class)),
                    items);
        }

        List<String> productIds() {
            return items.stream().map(Item::productId).toList();
        }
    }
}
