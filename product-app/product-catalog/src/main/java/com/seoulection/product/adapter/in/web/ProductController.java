package com.seoulection.product.adapter.in.web;

import com.seoulection.product.application.service.ProductService;
import com.seoulection.product.adapter.in.web.dto.ProductCatalogSliceResponse;
import com.seoulection.product.adapter.in.web.dto.ProductDetailResponse;
import lombok.RequiredArgsConstructor;
import com.seoulection.product.application.service.AvoidIngredientService;
import com.seoulection.product.domain.vo.ProductIngredientFilter;
import com.seoulection.product.domain.vo.ProductPriceRange;
import com.seoulection.product.adapter.in.web.dto.AvoidIngredientGroupsResponse;
import com.seoulection.product.adapter.in.web.dto.AvoidIngredientSuggestionsResponse;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;


@RestController
@RequestMapping("/api/v1/products")
@RequiredArgsConstructor
public class ProductController {
    private final ProductService productService;
    private final AvoidIngredientService avoidIngredientService;

    /**
     * <p>{@code minPrice}·{@code maxPrice}: 가격 범위(달러, 양 끝 포함, 한쪽만 줘도 됨). 정렬과 따로 조합된다.
     * 음수이거나 {@code minPrice > maxPrice}면 {@code INVALID_PRODUCT_QUERY}(400). 범위를 걸면 가격 없는 상품은 빠진다.
     */
    @GetMapping
    public ProductCatalogSliceResponse getProducts(
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer size,
            @RequestParam MultiValueMap<String, String> parameters
    ) {
        return ProductCatalogSliceResponse.from(
                productService.getProducts(
                        name, brand, category, sort, cursor, size,
                        ingredientFilter(parameters), new ProductPriceRange(minPrice, maxPrice)
                )
        );
    }

    /**
     * 공개 엔드포인트 — 기피 성분 그룹. 지금 상품에 하나도 걸리지 않는 그룹은 내려가지 않는다.
     * 받은 {@code code}를 목록 요청의 {@code avoidGroups}로 되돌려 보낸다.
     *
     * <p>⚠️ 아래 {@code /{productId}} 보다 구체적인 경로라 스프링이 이쪽을 먼저 고른다 — 상품 ID 가 이 이름과 같을 일은 없다.
     */
    @GetMapping("/avoid-ingredient-groups")
    public AvoidIngredientGroupsResponse getAvoidIngredientGroups() {
        return AvoidIngredientGroupsResponse.from(avoidIngredientService.getGroups());
    }

    /**
     * 공개 엔드포인트 — 기피 성분 자동완성. 이름 <b>부분 일치</b>로 후보를 주고(두 글자부터), 고른 값을 목록 요청의
     * {@code avoidIngredients}로 되돌려 보내면 필터는 그 이름과의 <b>완전 일치</b>로 동작한다.
     */
    @GetMapping("/avoid-ingredient-suggestions")
    public AvoidIngredientSuggestionsResponse getAvoidIngredientSuggestions(
            @RequestParam(required = false) String q
    ) {
        return new AvoidIngredientSuggestionsResponse(avoidIngredientService.suggest(q));
    }

    @GetMapping("/{productId}")
    public ProductDetailResponse getProduct(@PathVariable String productId) {
        return ProductDetailResponse.from(productService.getProduct(productId));
    }

    /**
     * {@code avoidGroups}·{@code avoidIngredients}(하나라도 들면 제외)·{@code includeIngredients}(전부 들어야 포함)는
     * 값마다 파라미터를 반복해서 받는다({@code ?avoidIngredients=a&avoidIngredients=b}).
     * {@code List<String>}으로 바인딩하면 값이 하나일 때 스프링이 쉼표로 쪼개는데, 성분 이름에는 쉼표가 들어간다
     * ({@code 1,2-hexanediol}) — 그래서 원본 값을 그대로 읽는다.
     */
    private ProductIngredientFilter ingredientFilter(MultiValueMap<String, String> parameters) {
        return new ProductIngredientFilter(
                avoidIngredientService.resolve(parameters.get("avoidGroups"), parameters.get("avoidIngredients")),
                avoidIngredientService.resolveRequired(parameters.get("includeIngredients"))
        );
    }
}
