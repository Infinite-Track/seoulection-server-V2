package com.seoulection.product.adapter.out.persistence.jpa;

import com.seoulection.product.domain.vo.ProductCatalogCursor;
import com.seoulection.product.domain.vo.ProductCatalogSearchCondition;
import com.seoulection.product.domain.vo.ProductCatalogSort;
import com.seoulection.product.domain.vo.ProductIngredientFilter;
import com.seoulection.product.domain.vo.ProductPriceRange;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 상품 목록 검색 SQL 을 <b>켜진 조건만</b> 넣어 만든다(기본 정렬·가격 오름·내림 세 정렬 공통).
 *
 * <p>예전에는 세 정렬이 각자 고정 쿼리였고, 꺼진 조건을 {@code (:name = '' or …)} 처럼 파라미터로 넘겨 막았다.
 * 그 모양은 두 가지가 비쌌다 (stage 부하테스트 LT-CHAIN-01, 상품 50배 = 8,600개·성분 30.7만 행):
 * <ol>
 *   <li><b>기피 성분 {@code not exists}</b> — 플래너가 이를 "기피 성분이 든 행 전체를 먼저 모아 해시"로 바꿨다
 *       (hashed SubPlan). 화면에는 20개면 되는데 매번 5,900행·3,260블록을 읽었다(쿼리 12.7ms).
 *       → {@code left join lateral (… limit 1)} 로 바꿔, 목록에 올릴 상품만 "기피 성분이 하나라도 있나"를
 *       찾자마자 멈추게 했다(193블록·1.1ms). 결과 집합·순서는 같다(5,450개 전부 비교).</li>
 *   <li><b>{@code (:cursor = '' or id > :cursor)}</b> — JDBC 가 같은 문장을 반복하면 Postgres 가 값을 모른 채 세운
 *       일반 계획(generic plan)을 쓸 수 있는데, 그 계획에서는 커서 위치로 점프하지 못하고 첫 상품부터 훑는다
 *       (뒤쪽 페이지 8,765블록). 켜진 조건만 넣으면 어느 계획이든 {@code id > 커서} 로 바로 점프한다(148블록).</li>
 * </ol>
 *
 * <p>성분 이름 비교식 {@link #NORMALIZED_NAME} 은 인덱스({@code ix_product_ingredient_normalized_name},
 * {@code ix_product_ingredient_product_normalized_name})의 식과 <b>글자 그대로 같아야</b> 플래너가 인덱스를 쓴다.
 *
 * <p>가격 정렬의 커서 조건은 정렬식과 글자 그대로 같아야 한다 — 한쪽만 coalesce 를 빠뜨리면 페이지 경계에서
 * 상품이 사라지거나 중복된다. 정렬 키 치환값은 {@link ProductCatalogSort#sortKeyOf} 한 곳에서 만든다.
 */
final class ProductCatalogSearchSql {

    static final String NORMALIZED_NAME = "lower(trim(coalesce(%1$s.inci_name, %1$s.raw_name)))";

    private final String sql;
    private final Map<String, Object> parameters;

    private ProductCatalogSearchSql(String sql, Map<String, Object> parameters) {
        this.sql = sql;
        this.parameters = parameters;
    }

    String sql() {
        return sql;
    }

    Map<String, Object> parameters() {
        return parameters;
    }

    static ProductCatalogSearchSql of(
            ProductCatalogSearchCondition condition,
            ProductCatalogSort sort,
            ProductCatalogCursor cursor,
            int limit
    ) {
        Map<String, Object> params = new LinkedHashMap<>();
        List<String> where = new ArrayList<>();
        StringBuilder sql = new StringBuilder("select catalog.* from products_catalog catalog");

        ProductIngredientFilter filter = condition.ingredientFilter();
        if (filter.excludesIngredients()) {
            // 상품마다 "기피 성분이 하나라도 있나"만 묻고 찾자마자 멈춘다 — 해시로 미리 다 모으는 계획을 막는다.
            // 텍스트 블록은 앞 공백을 지운다 — 앞 줄과 붙지 않게 줄바꿈을 먼저 넣는다.
            sql.append("\n").append("""
                     left join lateral (
                       select 1 as hit
                       from product_ingredient avoided
                       where avoided.product_id = catalog.id
                         and %s in (:excludedInciNames)
                       limit 1
                     ) avoided_hit on true""".formatted(name("avoided")));
            params.put("excludedInciNames", filter.excludedInciNames());
            // 전성분이 아예 없는 상품은 기피 성분이 없다고 단정할 수 없다 → 필터를 걸면 뺀다(예전과 같다).
            where.add("exists (select 1 from product_ingredient known where known.product_id = catalog.id)");
            where.add("avoided_hit.hit is null");
        }

        if (hasText(condition.name())) {
            where.add("lower(catalog.name) like lower('%' || :name || '%')");
            params.put("name", condition.name());
        }
        if (hasText(condition.brand())) {
            where.add("lower(catalog.brand) like lower('%' || :brand || '%')");
            params.put("brand", condition.brand());
        }
        if (hasText(condition.category())) {
            where.add("catalog.category = :category");
            params.put("category", condition.category());
        }

        if (filter.requiresIngredients()) {
            // 고른 이름이 <b>전부</b> 들어 있어야 한다 — 이 상품에 든 것의 가짓수가 고른 개수와 같은지로 본다.
            where.add("""
                    (select count(distinct %1$s)
                     from product_ingredient required
                     where required.product_id = catalog.id
                       and %1$s in (:requiredInciNames)) = :requiredCount""".formatted(name("required")));
            params.put("requiredInciNames", filter.requiredInciNames());
            params.put("requiredCount", (long) filter.requiredInciNames().size());
        }

        // 가격이 null 인 상품은 비교가 참이 아니라 범위를 걸면 빠진다 — 세 정렬이 같다.
        ProductPriceRange price = condition.priceRange();
        if (price.hasMin()) {
            where.add("catalog.price >= cast(:minPrice as numeric)");
            params.put("minPrice", price.minPrice());
        }
        if (price.hasMax()) {
            where.add("catalog.price <= cast(:maxPrice as numeric)");
            params.put("maxPrice", price.maxPrice());
        }

        // 가격 정렬인데 정렬 키가 없는 커서(=다른 정렬에서 받아온 커서)는 이어 읽을 위치를 모른다.
        // 첫 페이지로 되돌린다 — 엉뚱한 위치에서 이어 읽어 상품이 통째로 빠지는 것보다 낫다.
        ProductCatalogCursor effective =
                sort.isByPrice() && cursor != null && cursor.sortKey() == null ? null : cursor;

        String orderBy;
        switch (sort) {
            case DEFAULT -> {
                if (effective != null) {
                    where.add("catalog.id > :cursorProductId");
                    params.put("cursorProductId", effective.productId());
                }
                orderBy = "catalog.id asc";
            }
            case PRICE_ASC, PRICE_DESC -> {
                boolean asc = sort == ProductCatalogSort.PRICE_ASC;
                String key = "coalesce(catalog.price, cast(:nullPriceKey as numeric))";
                params.put("nullPriceKey",
                        asc ? ProductCatalogSort.NULL_PRICE_LAST_ASC : ProductCatalogSort.NULL_PRICE_LAST_DESC);
                if (effective != null) {
                    String after = asc ? ">" : "<";
                    where.add("(%1$s %2$s cast(:cursorSortKey as numeric) or (%1$s = cast(:cursorSortKey as numeric) and catalog.id > :cursorProductId))"
                            .formatted(key, after));
                    params.put("cursorSortKey", effective.sortKey());
                    params.put("cursorProductId", effective.productId());
                }
                orderBy = key + (asc ? " asc" : " desc") + ", catalog.id asc";
            }
            default -> throw new IllegalStateException("Unknown sort: " + sort);
        }

        if (!where.isEmpty()) {
            sql.append("\nwhere ").append(String.join("\n  and ", where));
        }
        sql.append("\norder by ").append(orderBy).append("\nlimit :limit");
        params.put("limit", limit);
        return new ProductCatalogSearchSql(sql.toString(), params);
    }

    private static String name(String alias) {
        return NORMALIZED_NAME.formatted(alias);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isEmpty();
    }
}
