package com.seoulection.product.presentation;

import com.seoulection.product.application.service.ProductService;
import com.seoulection.product.presentation.dto.response.ProductCatalogSliceResponse;
import com.seoulection.product.presentation.dto.response.ProductDetailResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;


@RestController
@RequestMapping("/api/v1/products")
@RequiredArgsConstructor
public class ProductController {
    private final ProductService productService;

    @GetMapping
    public ProductCatalogSliceResponse getProducts(
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer size
    ) {
        return ProductCatalogSliceResponse.from(
                productService.getProducts(name, brand, category, sort, cursor, size)
        );
    }

    @GetMapping("/{productId}")
    public ProductDetailResponse getProduct(@PathVariable String productId) {
        return ProductDetailResponse.from(productService.getProduct(productId));
    }
}
