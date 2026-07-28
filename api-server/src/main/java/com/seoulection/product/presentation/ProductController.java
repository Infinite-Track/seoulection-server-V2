package com.seoulection.product.presentation;

import com.seoulection.common.security.AuthenticatedUser;
import com.seoulection.product.application.service.ProductService;
import com.seoulection.product.presentation.dto.request.ProductRecommendRequest;
import com.seoulection.product.presentation.dto.response.ProductCatalogSliceResponse;
import com.seoulection.product.presentation.dto.response.ProductDetailResponse;
import com.seoulection.product.presentation.dto.response.ProductRecommendResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;

    /** 공개 엔드포인트 — 상품 기본 목록 및 상품명·브랜드·카테고리 검색. */
    @GetMapping
    public ProductCatalogSliceResponse getProducts(
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer size
    ) {
        return ProductCatalogSliceResponse.from(
                productService.getProducts(name, brand, category, cursor, size)
        );
    }

    /** 보호 엔드포인트. 추천은 토큰이 지목한 사용자 소유의 리포트에 대해서만 수행된다. */
    @PostMapping("/recommend")
    public ProductRecommendResponse recommend(@RequestBody ProductRecommendRequest request,
                                              @AuthenticationPrincipal AuthenticatedUser user) {
        return ProductRecommendResponse.from(
                productService.recommend(
                        user.userId(),
                        request.skinReportId(),
                        request.limit(),
                        request.algorithm(),
                        request.category()
                )
        );
    }

    /** 공개 엔드포인트 — 상품 단건 조회는 로그인 없이 가능하다. */
    @GetMapping("/{productId}")
    public ProductDetailResponse getProduct(@PathVariable String productId) {
        return ProductDetailResponse.from(productService.getProduct(productId));
    }
}
