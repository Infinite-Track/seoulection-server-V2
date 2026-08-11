package com.seoulection.product.application.service;

import com.seoulection.common.ratelimit.RateLimitExceededException;
import com.seoulection.common.ratelimit.RateLimiter;
import com.seoulection.product.application.client.RecommendationClient;
import com.seoulection.product.application.ProductCatalogCursorCodec;
import com.seoulection.product.application.dto.ProductCatalogItemResult;
import com.seoulection.product.application.dto.ProductCatalogSliceResult;
import com.seoulection.product.application.dto.ProductDetailResult;
import com.seoulection.product.application.dto.ProductDetailAnalysisResult;
import com.seoulection.product.application.dto.ProductReviewResult;
import com.seoulection.product.application.dto.ProductReviewSummaryResult;
import com.seoulection.product.application.dto.YoutuberReviewResult;
import com.seoulection.product.application.dto.ProductRecommendResult;
import com.seoulection.product.application.dto.ProductRecommendationBatchResult;
import com.seoulection.product.application.dto.RecommendationBatchRequest;
import com.seoulection.product.application.dto.RecommendationRequest;
import com.seoulection.product.domain.entity.EffectDescriptions;
import com.seoulection.product.domain.entity.ProductCatalog;
import com.seoulection.product.domain.entity.ProductInciAnalysis;
import com.seoulection.product.domain.entity.ProductCatalogSummary;
import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.product.domain.repository.ProductCatalogRepository;
import com.seoulection.product.domain.repository.ProductInciAnalysisRepository;
import com.seoulection.product.domain.vo.ProductCatalogCursor;
import com.seoulection.product.domain.vo.ProductCatalogSearchCondition;
import com.seoulection.product.domain.vo.ProductCatalogSort;
import com.seoulection.product.domain.vo.ProductId;
import com.seoulection.product.infrastructure.persistence.jpa.ProductReviewJpaRepository;
import com.seoulection.product.infrastructure.persistence.jpa.YoutuberReviewJpaRepository;
import com.seoulection.recommendation.application.RecommendationHistoryService;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.repository.PhotoQualityPolicyRepository;
import com.seoulection.skin.domain.repository.SkinReportRepository;
import com.seoulection.survey.application.SurveyFeatureResolver;
import com.seoulection.survey.application.dto.command.SubmitSurveyCommand;
import com.seoulection.survey.application.dto.result.SurveyDerivedInput;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ProductService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 50;
    private static final List<String> RECOMMENDATION_CATEGORIES = List.of(
            "treatments",
            "cleansers",
            "toners",
            "moisturizers",
            "sunscreens",
            "face masks"
    );

    private final SkinReportRepository skinReportRepository;
    private final RecommendationClient recommendationClient;
    private final ProductCatalogRepository productCatalogRepository;
    private final RecommendationHistoryService recommendationHistoryService;
    private final ProductCatalogCursorCodec productCatalogCursorCodec;
    private final SurveyFeatureResolver surveyFeatureResolver;
    private final RateLimiter rateLimiter;
    private final PhotoQualityPolicyRepository photoQualityPolicyRepository;
    private final ProductReviewJpaRepository productReviewJpaRepository;
    private final YoutuberReviewJpaRepository youtuberReviewJpaRepository;
    private final ProductInciAnalysisRepository productInciAnalysisRepository;

    @Value("${survey.guest-recommend.rate-limit.limit}")
    private int guestRecommendLimit;
    @Value("${survey.guest-recommend.rate-limit.window}")
    private Duration guestRecommendWindow;

    public ProductCatalogSliceResult getProducts(
            String name,
            String brand,
            String category,
            String sort,
            String encodedCursor,
            Integer requestedSize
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
                        normalize(category)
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

    public ProductRecommendResult recommend(
            Long userId,
            Long skinReportId,
            Integer limit,
            String algorithm,
            String category
    ) {
        SkinReport skinReport = skinReportRepository.findById(skinReportId)
                .orElseThrow(() -> new ProductException(
                        ProductException.Reason.SKIN_REPORT_NOT_FOUND,
                        "skinReportId=" + skinReportId
                ));

        if (!skinReport.userId().equals(userId)) {
            throw new ProductException(
                    ProductException.Reason.SKIN_REPORT_FORBIDDEN,
                    "userId=" + userId + ", skinReportUserId=" + skinReport.userId()
            );
        }

        List<RecommendationBatchRequest> batches = recommendationCategories(category).stream()
                .map(categoryName -> new RecommendationBatchRequest(
                        categoryName,
                        UUID.randomUUID()
                ))
                .toList();

        SurveyDerivedInput surveyInput = surveyFeatureResolver.resolve(userId);

        // 사진이 이 특징을 얼마나 신뢰할 수 있는지 — 분석 시점에 프론트가 선택으로 보내온 값이 있으면
        // 그걸 쓰고, 없으면(안 보냄, Mock, 옛 리포트) 어드민이 정한 기본값으로 대신한다.
        double photoWeight = skinReport.photoSharpness() != null
                ? skinReport.photoSharpness()
                : photoQualityPolicyRepository.find().defaultPhotoWeight();

        RecommendationRequest request = new RecommendationRequest(
                userId,
                skinReport.id(),
                skinReport.skinTypeCode(),
                skinReport.categories(),
                limit == null ? 5 : limit,
                algorithm,
                batches,
                surveyInput.avoidances(),
                surveyInput.categoryScores(),
                photoWeight
        );

        ProductRecommendResult recommendation = recommendationClient.recommend(request);
        List<ProductRecommendationBatchResult> verifiedBatches = batches.stream()
                .map(requestBatch -> findMatchingBatch(
                        recommendation,
                        requestBatch
                ))
                .map(this::removeUnavailableProducts)
                .toList();
        ProductRecommendResult result = new ProductRecommendResult(
                userId,
                recommendation.algorithm(),
                verifiedBatches
        );
        verifiedBatches.forEach(batch -> recommendationHistoryService.record(
                batch.batchId(),
                userId,
                skinReportId,
                recommendation.algorithm(),
                batch.results()
        ));
        return result;
    }

    /**
     * 비회원 "설문만" 경로 — 로그인·사진 분석 없이, 이번 요청에 실려온 설문 답만으로 추천한다.
     *
     * <p><b>아무것도 저장하지 않는다.</b> 설문 답을 {@code survey_answer}에 남기지 않고,
     * {@link RecommendationHistoryService#record}도 부르지 않는다 — 신원이 없는 사람의 임신·수유·
     * 알레르기 답변을 서버에 남기면, 유출됐을 때 누구 것인지 몰라 회수·통지가 불가능하다
     * (SEOUL-159/160에서 되돌린 이유와 같다). 재방문해도 답을 다시 입력해야 한다 — 그게 이 경로의 계약이다.
     *
     * <p>로그인이 없어 요청자를 구분할 방법이 IP뿐이다. {@code rateLimitKey}는 호출부(컨트롤러)가
     * 클라이언트 IP로 만들어 넘긴다 — 서비스 계층이 서블릿 타입을 알 필요는 없다.
     */
    public ProductRecommendResult recommendForGuestSurvey(
            String rateLimitKey,
            List<String> avoidances,
            List<SubmitSurveyCommand.AnswerInput> answers,
            Integer limit,
            String algorithm,
            String category
    ) {
        consumeGuestRecommendQuota(rateLimitKey);

        SurveyDerivedInput surveyInput = surveyFeatureResolver.resolveFromSubmission(avoidances, answers);

        List<RecommendationBatchRequest> batches = recommendationCategories(category).stream()
                .map(categoryName -> new RecommendationBatchRequest(
                        categoryName,
                        UUID.randomUUID()
                ))
                .toList();

        RecommendationRequest request = new RecommendationRequest(
                null,
                null,
                surveyInput.skinTypeCode(),
                List.of(),
                limit == null ? 5 : limit,
                algorithm,
                batches,
                surveyInput.avoidances(),
                surveyInput.categoryScores(),
                null  // 사진이 아예 없는 경로라 병합 가중치 자체가 의미 없다 — recommendation-server가 기본 처리
        );

        ProductRecommendResult recommendation = recommendationClient.recommend(request);
        List<ProductRecommendationBatchResult> verifiedBatches = batches.stream()
                .map(requestBatch -> findMatchingBatch(
                        recommendation,
                        requestBatch
                ))
                .map(this::removeUnavailableProducts)
                .toList();

        return new ProductRecommendResult(
                null,
                recommendation.algorithm(),
                verifiedBatches,
                surveyInput.categoryScores()
        );
    }

    private void consumeGuestRecommendQuota(String rateLimitKey) {
        RateLimiter.Decision decision = rateLimiter.tryConsume(
                "guest-recommend:ip:" + rateLimitKey,
                guestRecommendLimit,
                guestRecommendWindow
        );
        if (!decision.allowed()) {
            throw new RateLimitExceededException(
                    "Survey recommendations are limited to %2$d times every %1$d days.".formatted(guestRecommendWindow.toDays(), guestRecommendLimit),
                    decision.retryAfter(),
                    "비회원 설문 추천 한도 초과: ip=%s, limit=%d".formatted(rateLimitKey, guestRecommendLimit)
            );
        }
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
        ProductDetailAnalysisResult analysis = productInciAnalysisRepository
                .findByProductId(new ProductId(productId))
                .map(this::toDetailAnalysis)
                .orElse(null);
        return new ProductDetailResult(
                base.productId(), base.productName(), base.brand(), base.category(),
                base.thumbnailUrl(), base.mentionCount(), base.adRatio(), base.price(), base.content(),
                base.url(), base.domain(), base.images(), productReviews, youtuberReviews, reviewSummary, analysis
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

    /** 같은 크리에이터가 같은 제품을 여러 영상에서 언급해도 상세에는 한 건만 보인다. */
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

    private ProductDetailAnalysisResult toDetailAnalysis(ProductInciAnalysis analysis) {
        return new ProductDetailAnalysisResult(
                analysis.overallSafetyScore(),
                analysis.inciCoverage(),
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

    private List<String> recommendationCategories(String category) {
        String normalized = normalize(category)
                .toLowerCase()
                .replace('_', ' ');
        if (normalized.isEmpty() || normalized.equals("all")) {
            return RECOMMENDATION_CATEGORIES;
        }
        if (!RECOMMENDATION_CATEGORIES.contains(normalized)) {
            throw new ProductException(
                    ProductException.Reason.INVALID_PRODUCT_QUERY,
                    "지원하지 않는 추천 카테고리 category=" + category
            );
        }
        return List.of(normalized);
    }

    private ProductRecommendationBatchResult findMatchingBatch(
            ProductRecommendResult recommendation,
            RecommendationBatchRequest requestBatch
    ) {
        if (recommendation == null || recommendation.batches() == null) {
            throw unavailableRecommendationResponse(requestBatch);
        }

        return recommendation.batches().stream()
                .filter(batch -> requestBatch.batchId().equals(batch.batchId()))
                .filter(batch -> requestBatch.category().equals(batch.category()))
                .findFirst()
                .orElseThrow(() -> unavailableRecommendationResponse(requestBatch));
    }

    private ProductException unavailableRecommendationResponse(
            RecommendationBatchRequest requestBatch
    ) {
        return new ProductException(
                ProductException.Reason.RECOMMENDATION_UNAVAILABLE,
                "추천 서버 배치 응답 불일치 category="
                        + requestBatch.category()
                        + ", batchId="
                        + requestBatch.batchId()
        );
    }

    /** Recommendation-server data can lag behind the catalog import; never expose dead detail links. */
    private ProductRecommendationBatchResult removeUnavailableProducts(ProductRecommendationBatchResult batch) {
        Set<String> ids = batch.results().stream()
                .map(result -> result.productId())
                .collect(java.util.stream.Collectors.toSet());
        if (ids.isEmpty()) {
            return batch;
        }
        Set<String> availableIds = new HashSet<>(productCatalogRepository.findSummariesByIds(ids).stream()
                .map(summary -> summary.id())
                .toList());
        return new ProductRecommendationBatchResult(
                batch.category(), batch.batchId(),
                batch.results().stream()
                        .filter(result -> availableIds.contains(result.productId()))
                        .toList()
        );
    }
}
