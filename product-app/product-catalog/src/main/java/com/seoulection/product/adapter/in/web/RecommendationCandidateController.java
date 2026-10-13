package com.seoulection.product.adapter.in.web;

import com.seoulection.product.application.dto.ProductCatalogItemResult;
import com.seoulection.product.application.dto.ProductCatalogSliceResult;
import com.seoulection.product.application.service.AvoidIngredientService;
import com.seoulection.product.application.port.out.ProductCatalogRepository;
import com.seoulection.product.domain.vo.AvoidIngredientGroup;
import com.seoulection.product.domain.vo.ProductCatalogSearchCondition;
import com.seoulection.product.domain.vo.ProductCatalogSort;
import com.seoulection.product.domain.vo.ProductIngredientFilter;
import com.seoulection.product.adapter.in.web.dto.ProductCatalogSliceResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * recommendation-app 이 부르는 조회 API. 점수 계산은 그쪽이 하고, 여기서는 <b>상품 쪽 사실</b>만 준다 —
 * 정규화된 특징·위험도, 그리고 성분으로 판정하는 두 값.
 *
 * <ul>
 *   <li>{@code alcohol_risk} — 건조 알코올({@link AvoidIngredientGroup#DRYING_ALCOHOL})이 든 상품이면 1.
 *       products_normalized 에 알코올 컬럼이 없어 전성분에서 직접 판정한다. 설문 ALCOHOL_SENSITIVE 하드 필터용.</li>
 *   <li>{@code fragrance_ingredient_hit} — 전성분에 parfum/fragrance 표기가 있으면 1. 설문 FRAGRANCE_ALLERGY 하드 필터가
 *       리뷰 분석값 {@code fragrance_risk} 와 함께 본다.</li>
 *   <li>{@code avoided_ingredient_hit} — 요청에 실려 온 기피 성분이 하나라도 든 상품이면 1.</li>
 * </ul>
 *
 * <p>🔴 <b>그룹 → 성분 이름은 여기(product)가 유일한 출처다.</b> V1 은 추천 서버가 건조 알코올 목록을 따로 들고 있었지만
 * (두 벌), V2 는 추천 쪽이 그룹도 이름 목록도 모르고 그룹 코드를 그대로 넘긴다. 이름 비교는 목록 필터와 같은 식이다 —
 * {@code lower(trim(coalesce(inci_name, raw_name)))} 와의 완전 일치.
 */
@RestController
@RequiredArgsConstructor
public class RecommendationCandidateController {

    /** 추천 서버가 한 번에 점수 매기는 상품 수 상한. For Your Skin 목록도 같은 상한을 쓴다. */
    private static final int MAX_PRODUCTS = 500;
    private static final String INCI_NAME = "lower(trim(coalesce(ingredient.inci_name, ingredient.raw_name)))";

    private final NamedParameterJdbcTemplate jdbc;
    private final AvoidIngredientService avoidIngredientService;
    private final ProductCatalogRepository productCatalogRepository;

    @Value("${app.service-api-key:}")
    private String serviceKey;

    /**
     * @param parameters {@code avoidGroups}·{@code avoidIngredients} — <b>저장된 설문 답</b>에서 온 값이다. 그룹이 아닌
     *                   코드(NONE)가 섞여 있을 수 있어 모르는 코드는 건너뛴다(여기서 400 을 내면 저장된 답 때문에 추천이 막힌다).
     */
    @GetMapping("/api/v1/products/recommendation-candidates")
    public List<Map<String, Object>> candidates(@RequestParam(defaultValue = "500") int limit,
                                                @RequestParam MultiValueMap<String, String> parameters,
                                                @RequestHeader(value = "X-Service-Key", defaultValue = "") String key) {
        requireServiceKey(key);
        if (limit < 1 || limit > MAX_PRODUCTS) {
            throw new IllegalArgumentException("Candidate limit must be between 1 and 500.");
        }
        Set<String> avoided = avoidIngredientService.resolveSurvey(
                parameters.get("avoidGroups"), parameters.get("avoidIngredients"));
        return jdbc.queryForList("""
                SELECT
                    normalized.product_id,
                    catalog.name AS product_name,
                    catalog.brand,
                    catalog.category,
                    catalog.thumbnail_url,
                    normalized.wrinkle,
                    normalized.oily_intensity,
                    normalized.pores,
                    normalized.blackhead,
                    normalized.acne,
                    normalized.sensitivity,
                    normalized.melanin,
                    normalized.water,
                    normalized.rough,
                    normalized.red_spot,
                    normalized.skin_type_dry,
                    normalized.skin_type_combination,
                    normalized.skin_type_normal,
                    normalized.skin_type_oily,
                    normalized.allergen_risk,
                    normalized.pregnancy_risk,
                    normalized.comedogenicity_risk,
                    normalized.fragrance_risk,
                    normalized.irritancy_risk,
                    CASE WHEN EXISTS (
                        SELECT 1 FROM product_ingredient ingredient
                        WHERE ingredient.product_id = normalized.product_id
                          AND %s IN (:dryingAlcohols)
                    ) THEN 1 ELSE 0 END AS alcohol_risk,
                    -- fragrance_risk 는 리뷰 텍스트 분석값이라 전성분에 향료가 있어도 0일 수 있다(V1 #76).
                    -- 표기가 "fragrance / parfum", "fragrance(parfum)"처럼 제각각이라 부분 일치로 본다
                    -- (알코올과 달리 이 두 단어를 포함하는 무관한 성분이 없다).
                    CASE WHEN EXISTS (
                        SELECT 1 FROM product_ingredient ingredient
                        WHERE ingredient.product_id = normalized.product_id
                          AND lower(coalesce(ingredient.inci_name, '') || ' ' || ingredient.raw_name) ~ '(parfum|fragrance)'
                    ) THEN 1 ELSE 0 END AS fragrance_ingredient_hit,
                    CASE WHEN EXISTS (
                        SELECT 1 FROM product_ingredient ingredient
                        WHERE ingredient.product_id = normalized.product_id
                          AND %s IN (:avoided)
                    ) THEN 1 ELSE 0 END AS avoided_ingredient_hit
                FROM products_normalized normalized
                JOIN products_catalog catalog
                  ON catalog.id = normalized.product_id
                LIMIT :limit
                """.formatted(INCI_NAME, INCI_NAME),
                new MapSqlParameterSource()
                        .addValue("dryingAlcohols", AvoidIngredientGroup.DRYING_ALCOHOL.inciNames())
                        // in () 은 문법 오류다 — 빈 문자열은 어떤 성분 이름과도 일치하지 않는다.
                        .addValue("avoided", avoided.isEmpty() ? List.of("") : avoided)
                        .addValue("limit", limit));
    }

    /**
     * "For Your Skin" 정렬의 재료 — 기본 목록과 <b>같은 조건</b>(브랜드·카테고리·성분 필터)으로 거른 카탈로그 상품을
     * 페이지 없이 준다. recommendation-app 이 이 목록을 자기 점수 순으로 다시 세운다(V1 #67).
     *
     * <p>어떤 상품이 그 카테고리에 속하는지는 카탈로그가 정한다 — 추천 쪽의 카테고리는 상품명 키워드 매칭이라 어긋날 수 있다.
     * 정렬을 바꿔도 탭의 상품 구성이 같아야 하므로 목록은 여기서 만든다.
     *
     * <p>성분 파라미터는 <b>화면에서 고른 값</b>이라 기본 목록과 같이 엄격하게 본다(모르는 그룹 코드는 400).
     * 경로가 {@code /internal/**} 이라 서비스 키는 {@code ServiceKeyFilter} 가 검사한다.
     */
    @GetMapping("/internal/v1/products/catalog-items")
    public ProductCatalogSliceResponse catalogItems(@RequestParam(required = false) String brand,
                                                    @RequestParam(required = false) String category,
                                                    @RequestParam MultiValueMap<String, String> parameters) {
        ProductIngredientFilter filter = new ProductIngredientFilter(
                avoidIngredientService.resolve(parameters.get("avoidGroups"), parameters.get("avoidIngredients")),
                avoidIngredientService.resolveRequired(parameters.get("includeIngredients")));
        List<ProductCatalogItemResult> items = productCatalogRepository.search(
                        new ProductCatalogSearchCondition("", trim(brand), trim(category), filter),
                        ProductCatalogSort.DEFAULT, null, MAX_PRODUCTS)
                .stream().map(ProductCatalogItemResult::from).toList();
        return ProductCatalogSliceResponse.from(new ProductCatalogSliceResult(items, null, false));
    }

    private void requireServiceKey(String key) {
        if (serviceKey.isBlank() || !MessageDigest.isEqual(
                serviceKey.getBytes(StandardCharsets.UTF_8), key.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
