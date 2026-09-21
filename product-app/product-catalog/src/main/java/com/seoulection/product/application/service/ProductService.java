package com.seoulection.product.application.service;

import com.seoulection.product.application.ProductCatalogCursorCodec;
import com.seoulection.product.application.dto.ProductCatalogItemResult;
import com.seoulection.product.application.dto.ProductCatalogSliceResult;
import com.seoulection.product.application.dto.ProductDetailResult;
import com.seoulection.product.application.dto.ProductDetailAnalysisResult;
import com.seoulection.product.application.dto.ProductReviewResult;
import com.seoulection.product.application.dto.ProductReviewSummaryResult;
import com.seoulection.product.application.dto.ReviewKeywordResult;
import com.seoulection.product.application.dto.YoutuberReviewResult;
import com.seoulection.product.domain.entity.EffectDescriptions;
import com.seoulection.product.domain.entity.ProductCatalog;
import com.seoulection.product.domain.entity.ProductAnalysis;
import com.seoulection.product.domain.entity.ProductCatalogSummary;
import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.product.domain.repository.ProductCatalogRepository;
import com.seoulection.product.domain.repository.ProductAnalysisRepository;
import com.seoulection.product.domain.vo.ProductCatalogCursor;
import com.seoulection.product.domain.vo.ProductCatalogSearchCondition;
import com.seoulection.product.domain.vo.ProductCatalogSort;
import com.seoulection.product.domain.vo.ProductIngredientFilter;
import com.seoulection.product.domain.vo.ProductId;
import com.seoulection.product.infrastructure.persistence.jpa.ProductReviewJpaRepository;
import com.seoulection.product.infrastructure.persistence.jpa.ReviewKeywordJpaRepository;
import com.seoulection.product.infrastructure.persistence.jpa.YoutuberReviewJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ProductService {
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 50;
    private final ProductCatalogRepository productCatalogRepository;
    private final ProductCatalogCursorCodec productCatalogCursorCodec;
    private final ProductReviewJpaRepository productReviewJpaRepository;
    private final YoutuberReviewJpaRepository youtuberReviewJpaRepository;
    private final ProductAnalysisRepository productAnalysisRepository;
    private final ReviewKeywordJpaRepository reviewKeywordJpaRepository;

    public ProductCatalogSliceResult getProducts(
            String name,
            String brand,
            String category,
            String sort,
            String encodedCursor,
            Integer requestedSize
    ) {
        return getProducts(name, brand, category, sort, encodedCursor, requestedSize, ProductIngredientFilter.NONE);
    }

    /** {@code ingredientFilter} — 기피 성분(하나라도 들면 제외)·포함 성분(전부 들어야 포함). 쿼리 안에서 걸린다. */
    public ProductCatalogSliceResult getProducts(
            String name,
            String brand,
            String category,
            String sort,
            String encodedCursor,
            Integer requestedSize,
            ProductIngredientFilter ingredientFilter
    ) {
        int size = requestedSize == null ? DEFAULT_PAGE_SIZE : requestedSize;
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ProductException(
                    ProductException.Reason.INVALID_PRODUCT_QUERY,
                    "상품 목록 size 범위 초과 size=" + size
            );
        }

        ProductCatalogSort sortBy = ProductCatalogSort.from(sort);
        ProductCatalogCursor cursor = productCatalogCursorCodec.decode(encodedCursor);
        List<ProductCatalogSummary> fetched = productCatalogRepository.search(
                new ProductCatalogSearchCondition(
                        normalize(name),
                        normalize(brand),
                        normalize(category),
                        ingredientFilter
                ),
                sortBy,
                cursor,
                size + 1
        );

        boolean hasNext = fetched.size() > size;
        List<ProductCatalogSummary> pageItems = hasNext
                ? new ArrayList<>(fetched.subList(0, size))
                : fetched;

        String nextCursor = null;
        if (hasNext && !pageItems.isEmpty()) {
            ProductCatalogSummary last = pageItems.get(pageItems.size() - 1);
            // 정렬 기준이 바뀌면 커서가 가리키는 위치도 바뀐다 — 다음 페이지의 시작점은
            // "마지막 상품의 정렬 키 + id"다. 기본 정렬은 정렬 키가 없어 id만 담긴다.
            nextCursor = productCatalogCursorCodec.encode(
                    new ProductCatalogCursor(last.id(), sortBy.sortKeyOf(last.price()))
            );
        }

        return new ProductCatalogSliceResult(
                pageItems.stream()
                        .map(ProductCatalogItemResult::from)
                        .toList(),
                nextCursor,
                hasNext
        );
    }

    public ProductDetailResult getProduct(String productId) {
        ProductCatalog product = productCatalogRepository.findById(new ProductId(productId))
                .orElseThrow(() -> new ProductException(
                        ProductException.Reason.PRODUCT_NOT_FOUND,
                        "productId=" + productId
                ));
        ProductDetailResult base = ProductDetailResult.from(product);
        List<ProductReviewResult> productReviews = productReviewJpaRepository
                .findAllByProductIdOrderByIdAsc(productId)
                .stream().map(entity -> entity.toResult()).toList();
        List<YoutuberReviewResult> youtuberReviews = deduplicateCreatorReviews(youtuberReviewJpaRepository
                .findAllByProductIdOrderByIdAsc(productId)
                .stream().map(entity -> entity.toResult()).toList());
        ProductReviewSummaryResult reviewSummary = summarizeReviews(productReviews, youtuberReviews);
        ProductDetailAnalysisResult analysis = toDetailAnalysis(
                productAnalysisRepository.findByProductId(new ProductId(productId)));
        List<ReviewKeywordResult> reviewKeywords = reviewKeywordJpaRepository
                .findAllByProductIdOrderByMultipleDescKeywordAsc(productId)
                .stream().map(entity -> entity.toResult()).toList();
        return new ProductDetailResult(
                base.productId(), base.productName(), base.brand(), base.category(),
                base.thumbnailUrl(), base.mentionCount(), base.adRatio(), base.price(), base.content(),
                base.purchaseLinks(), base.images(), productReviews, youtuberReviews, reviewSummary, analysis,
                reviewKeywords
        );
    }

    private ProductReviewSummaryResult summarizeReviews(
            List<ProductReviewResult> productReviews,
            List<YoutuberReviewResult> youtuberReviews
    ) {
        int positive = productReviews.stream()
                .map(ProductReviewResult::positiveTagCount)
                .filter(java.util.Objects::nonNull)
                .mapToInt(Integer::intValue)
                .sum();
        int negative = productReviews.stream()
                .map(ProductReviewResult::negativeTagCount)
                .filter(java.util.Objects::nonNull)
                .mapToInt(Integer::intValue)
                .sum();
        return new ProductReviewSummaryResult(
                (int) productReviews.stream().filter(review -> review.positiveTag() != null || review.negativeTag() != null).count(),
                positive,
                negative,
                positive + negative,
                youtuberReviews.size()
        );
    }

    private List<YoutuberReviewResult> deduplicateCreatorReviews(List<YoutuberReviewResult> reviews) {
        Map<String, YoutuberReviewResult> distinct = new LinkedHashMap<>();
        for (YoutuberReviewResult review : reviews) {
            String creator = review.youtuberName() == null || review.youtuberName().isBlank()
                    ? review.videoUrl()
                    : review.youtuberName().trim().toLowerCase(Locale.ROOT);
            if (creator != null && !creator.isBlank()) {
                distinct.putIfAbsent(creator, review);
            }
        }
        return List.copyOf(distinct.values());
    }

    /**
     * 상세의 성분 분석은 product_ingredient(성분별 INCI 분석)와 product_efficacies(효능 + 기여 성분 연결)로만 만든다.
     * 옛 product_inci_analysis(jsonb 한 덩어리)는 V21 에서 없앴다 — 상품 단위 요약값(overallSafetyScore·inciCoverage)도
     * 같이 사라졌다(V1 #60 과 같은 계약).
     *
     * @return 성분도 효능도 없으면 null — 응답의 analysis 가 null 이면 화면은 분석 영역을 그리지 않는다.
     */
    private ProductDetailAnalysisResult toDetailAnalysis(ProductAnalysis analysis) {
        if (analysis.isEmpty()) {
            return null;
        }
        return new ProductDetailAnalysisResult(
                analysis.ingredients().declared(),
                analysis.ingredients().parsed().stream()
                        .map(ingredient -> new ProductDetailAnalysisResult.Ingredient(
                                ingredient.inciName(), ingredient.safetyScore(), ingredient.safetyLevel(),
                                ingredient.isAllergen(), ingredient.allergenTypes(),
                                ingredient.comedogenicityRating(), ingredient.irritancyPotential(),
                                ingredient.pregnancySafe(), ingredient.found()
                        ))
                        .toList(),
                analysis.effects().stream()
                        .map(effect -> new ProductDetailAnalysisResult.Effect(
                                effect.target(), EffectDescriptions.describe(effect.target()),
                                effect.contributingIngredientCount(),
                                effect.contributingIngredients(), effect.compositeStrength(), effect.bestEvidenceLevel()
                        ))
                        .toList()
        );
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim();
    }
}
