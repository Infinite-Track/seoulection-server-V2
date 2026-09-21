package com.seoulection.product.application.dto;

import com.seoulection.product.domain.entity.ProductCatalog;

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
        List<PurchaseLinkResult> purchaseLinks,
        List<String> images,
        List<ProductReviewResult> productReviews,
        List<YoutuberReviewResult> youtuberReviews,
        ProductReviewSummaryResult reviewSummary,
        ProductDetailAnalysisResult analysis,
        List<ReviewKeywordResult> reviewKeywords
) {
    public ProductDetailResult {
        reviewKeywords = reviewKeywords == null ? List.of() : List.copyOf(reviewKeywords);
    }

    /** Backward-compatible constructor for callers that only have catalog data. */
    public ProductDetailResult(
            String productId, String productName, String brand, String category,
            String thumbnailUrl, Long mentionCount, BigDecimal adRatio, BigDecimal price,
            String content, List<PurchaseLinkResult> purchaseLinks
    ) {
        this(productId, productName, brand, category, thumbnailUrl, mentionCount, adRatio, price,
                content, purchaseLinks == null ? List.of() : List.copyOf(purchaseLinks),
                thumbnailUrl == null ? List.of() : List.of(thumbnailUrl),
                List.of(), List.of(), new ProductReviewSummaryResult(0, 0, 0, 0, 0), null, List.of());
    }

    public static ProductDetailResult from(ProductCatalog product) {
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
                product.productUrls().stream().map(PurchaseLinkResult::from).toList(),
                product.thumbnailUrl() == null ? List.of() : List.of(product.thumbnailUrl()),
                List.of(), List.of(), new ProductReviewSummaryResult(0, 0, 0, 0, 0), null, List.of()
        );
    }
}
