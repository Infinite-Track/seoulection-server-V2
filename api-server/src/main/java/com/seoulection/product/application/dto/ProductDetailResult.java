package com.seoulection.product.application.dto;

import com.seoulection.product.domain.entity.ProductCatalog;
import com.seoulection.product.domain.vo.ProductUrl;

import java.math.BigDecimal;
import java.util.List;

public record ProductDetailResult(
        String productId,
        String productName,
        String brand,
        String category,
        String thumbnailUrl,
        Long mentionCount,
        BigDecimal adRatio,
        BigDecimal price,
        String content,
        String url,
        String domain,
        List<String> images,
        List<ProductReviewResult> productReviews,
        List<YoutuberReviewResult> youtuberReviews,
        ProductReviewSummaryResult reviewSummary,
        ProductDetailAnalysisResult analysis
) {
    /** Backward-compatible constructor for callers that only have catalog data. */
    public ProductDetailResult(
            String productId, String productName, String brand, String category,
            String thumbnailUrl, Long mentionCount, BigDecimal adRatio, BigDecimal price,
            String content, String url, String domain
    ) {
        this(productId, productName, brand, category, thumbnailUrl, mentionCount, adRatio, price,
                content, url, domain,
                thumbnailUrl == null ? List.of() : List.of(thumbnailUrl),
                List.of(), List.of(), new ProductReviewSummaryResult(0, 0, 0, 0, 0), null);
    }

    public static ProductDetailResult from(ProductCatalog product) {
        ProductUrl productUrl = product.productUrl();
        return new ProductDetailResult(
                product.id(),
                product.name(),
                product.brand(),
                product.category(),
                product.thumbnailUrl(),
                product.mentionCount(),
                product.adRatio(),
                product.price(),
                product.content(),
                productUrl == null ? null : productUrl.url(),
                productUrl == null ? null : productUrl.domain(),
                product.thumbnailUrl() == null ? List.of() : List.of(product.thumbnailUrl()),
                List.of(), List.of(), new ProductReviewSummaryResult(0, 0, 0, 0, 0), null
        );
    }
}
