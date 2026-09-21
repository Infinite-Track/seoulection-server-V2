package com.seoulection.product.presentation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.product.application.dto.ProductDetailResult;
import com.seoulection.product.application.dto.ProductReviewResult;
import com.seoulection.product.application.dto.YoutuberReviewResult;
import com.seoulection.product.application.dto.ProductDetailAnalysisResult;
import com.seoulection.product.application.dto.ProductReviewSummaryResult;
import com.seoulection.product.application.dto.ReviewKeywordResult;
import com.seoulection.product.application.dto.PurchaseLinkResult;

import java.math.BigDecimal;
import java.util.List;

public record ProductDetailResponse(
        @JsonProperty("product_id")
        String productId,
        @JsonProperty("product_name")
        String productName,
        String brand,
        String category,
        @JsonProperty("thumbnail_url")
        String thumbnailUrl,
        @JsonProperty("mention_count")
        Long mentionCount,
        @JsonProperty("ad_ratio")
        BigDecimal adRatio,
        BigDecimal price,
        String content,
        String url,
        String domain,
        @JsonProperty("purchase_links") List<PurchaseLinkResult> purchaseLinks,
        List<String> images,
        @JsonProperty("product_reviews") List<ProductReviewResult> productReviews,
        @JsonProperty("youtuber_reviews") List<YoutuberReviewResult> youtuberReviews,
        @JsonProperty("review_summary") ProductReviewSummaryResult reviewSummary,
        ProductDetailAnalysisResult analysis,
        @JsonProperty("review_keywords") List<ReviewKeywordResult> reviewKeywords
) {
    public static ProductDetailResponse from(ProductDetailResult product) {
        var links = product.purchaseLinks();
        var primary = links.isEmpty() ? null : links.get(0);
        return new ProductDetailResponse(
                product.productId(),
                product.productName(),
                product.brand(),
                product.category(),
                product.thumbnailUrl(),
                product.mentionCount(),
                product.adRatio(),
                product.price(),
                product.content(),
                primary == null ? null : primary.url(),
                primary == null ? null : primary.domain(),
                links,
                product.images(),
                product.productReviews(),
                product.youtuberReviews(),
                product.reviewSummary(),
                product.analysis(),
                product.reviewKeywords()
        );
    }
}
