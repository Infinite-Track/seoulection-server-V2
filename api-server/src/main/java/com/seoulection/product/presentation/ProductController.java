package com.seoulection.product.presentation;

import com.seoulection.common.UnauthenticatedException;
import com.seoulection.product.application.service.ProductService;
import com.seoulection.product.presentation.dto.request.ProductRecommendRequest;
import com.seoulection.product.presentation.dto.response.ProductDetailResponse;
import com.seoulection.product.presentation.dto.response.ProductRecommendResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;

    @PostMapping("/recommend")
    public ProductRecommendResponse recommend(@RequestBody ProductRecommendRequest request, HttpSession session) {
        Long userId = currentUserId(session);
        return ProductRecommendResponse.from(
                productService.recommend(userId, request.skinReportId(), request.limit())
        );
    }

    @GetMapping("/{productId}")
    public ProductDetailResponse getProduct(@PathVariable String productId) {
        return ProductDetailResponse.from(productService.getProduct(productId));
    }

    private Long currentUserId(HttpSession session) {
        Object userId = session.getAttribute("userId");
        if (userId == null) {
            throw new UnauthenticatedException("로그인이 필요합니다.");
        }
        return (Long) userId;
    }
}
