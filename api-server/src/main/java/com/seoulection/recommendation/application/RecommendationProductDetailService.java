package com.seoulection.recommendation.application;

import com.seoulection.common.ratelimit.RateLimitExceededException;
import com.seoulection.common.ratelimit.RateLimiter;
import com.seoulection.product.application.dto.FeatureContributionResult;
import com.seoulection.product.application.dto.ProductReviewResult;
import com.seoulection.product.application.dto.ProductReviewSummaryResult;
import com.seoulection.product.application.dto.YoutuberReviewResult;
import com.seoulection.product.domain.entity.EffectDescriptions;
import com.seoulection.product.domain.entity.ProductCatalog;
import com.seoulection.product.domain.entity.ProductEfficacyEffect;
import com.seoulection.product.domain.entity.ProductInciAnalysis;
import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.product.domain.repository.ProductCatalogRepository;
import com.seoulection.product.domain.repository.ProductInciAnalysisRepository;
import com.seoulection.product.domain.vo.ProductId;
import com.seoulection.product.infrastructure.persistence.jpa.ProductReviewJpaRepository;
import com.seoulection.product.infrastructure.persistence.jpa.YoutuberReviewJpaRepository;
import com.seoulection.product.presentation.dto.request.GuestProductDetailRequest;
import com.seoulection.recommendation.application.dto.RecommendationProductDetailResult;
import com.seoulection.recommendation.domain.entity.RecommendationBatch;
import com.seoulection.recommendation.domain.entity.RecommendationItem;
import com.seoulection.recommendation.domain.exception.RecommendationHistoryException;
import com.seoulection.recommendation.domain.repository.RecommendationHistoryRepository;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.repository.SkinReportRepository;
import com.seoulection.skin.domain.vo.CategoryScore;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RecommendationProductDetailService {

    private static final Map<String, List<String>> CONCERN_TARGETS = Map.ofEntries(
            Map.entry(
                    "wrinkle",
                    List.of(
                            "anti_wrinkle",
                            "anti_aging",
                            "collagen_stimulating",
                            "elasticity",
                            "antioxidant",
                            "photoprotection"
                    )
            ),
            Map.entry("blackhead", List.of("exfoliating")),
            Map.entry("acne", List.of("anti_acne", "sebum_control")),
            Map.entry(
                    "sensitivity",
                    List.of(
                            "anti_inflammatory",
                            "wound_healing",
                            "microbiome_balance"
                    )
            ),
            Map.entry(
                    "melanin",
                    List.of(
                            "anti_hyperpigmentation",
                            "brightening",
                            "antioxidant"
                    )
            ),
            Map.entry("water", List.of("hydration")),
            Map.entry("rough", List.of("exfoliating", "barrier_repair")),
            Map.entry(
                    "red_spot",
                    List.of("anti_inflammatory", "microbiome_balance")
            ),
            Map.entry("oily_intensity", List.of("sebum_control"))
    );

    private final RecommendationHistoryRepository recommendationRepository;
    private final ProductCatalogRepository productCatalogRepository;
    private final ProductInciAnalysisRepository inciAnalysisRepository;
    private final SkinReportRepository skinReportRepository;
    private final ProductReviewJpaRepository productReviewJpaRepository;
    private final YoutuberReviewJpaRepository youtuberReviewJpaRepository;
    private final RateLimiter rateLimiter;

    @Value("${survey.guest-recommend-detail.rate-limit.limit}")
    private int guestDetailLimit;
    @Value("${survey.guest-recommend-detail.rate-limit.window}")
    private Duration guestDetailWindow;

    public RecommendationProductDetailResult getDetail(
            Long userId,
            UUID batchId,
            String productId
    ) {
        RecommendationBatch batch = recommendationRepository
                .findOwnedBatch(batchId, userId)
                .orElseThrow(() -> recommendationNotFound(batchId, productId));
        RecommendationItem item = recommendationRepository
                .findOwnedItem(batchId, userId, productId)
                .orElseThrow(() -> recommendationNotFound(batchId, productId));
        SkinReport skinReport = skinReportRepository.findById(batch.skinReportId())
                .filter(report -> report.userId().equals(userId))
                .orElseThrow(() -> recommendationNotFound(batchId, productId));
        Map<String, Double> skinScores = skinReport.categories().stream()
                .collect(Collectors.toMap(
                        CategoryScore::key,
                        CategoryScore::score,
                        (first, ignored) -> first,
                        LinkedHashMap::new
                ));

        ProductAndAnalysis loaded = loadProductAndAnalysis(productId);
        Map<String, FeatureContributionSnapshot> contributions =
                extractContributions(item.scoreDetail());
        List<RecommendationProductDetailResult.FeatureReason> topFeatures = buildTopFeatures(
                item.matchedFeatures(), contributions, skinScores, loaded.effectsByTarget()
        );

        return assembleResult(
                batchId, loaded.product(), loaded.analysis(), topFeatures, item.finalScore(), item.riskScore()
        );
    }

    /**
     * 공개 엔드포인트 — 비회원 큐레이션 상세. 비회원 추천은 배치를 저장하지 않으므로(recommendForGuestSurvey
     * 참고), 회원처럼 batchId로 저장된 매칭 정보를 조회할 수 없다. 대신 guest-recommend 응답에서 클라이언트가
     * 이미 받은 매칭 정보(matched_features/feature_contributions/survey_categories)를 이번 요청에 그대로
     * 실어 보내면, 그 값만으로 동일한 "왜 이 제품인지" 비교를 계산한다 — 서버는 아무것도 조회·저장하지 않는다
     * (상품/성분처럼 회원과 공통인 공개 데이터는 제외).
     */
    public RecommendationProductDetailResult getGuestDetail(
            GuestProductDetailRequest request,
            String rateLimitKey
    ) {
        consumeGuestDetailQuota(rateLimitKey);

        Map<String, Double> skinScores = request.surveyCategories().stream()
                .collect(Collectors.toMap(
                        CategoryScore::key,
                        CategoryScore::score,
                        (first, ignored) -> first,
                        LinkedHashMap::new
                ));

        ProductAndAnalysis loaded = loadProductAndAnalysis(request.productId());
        Map<String, FeatureContributionSnapshot> contributions = request.featureContributions().stream()
                .collect(Collectors.toMap(
                        FeatureContributionResult::feature,
                        contribution -> new FeatureContributionSnapshot(
                                contribution.contribution(), contribution.targets()
                        ),
                        (first, ignored) -> first,
                        LinkedHashMap::new
                ));
        List<RecommendationProductDetailResult.FeatureReason> topFeatures = buildTopFeatures(
                request.matchedFeatures(), contributions, skinScores, loaded.effectsByTarget()
        );

        return assembleResult(
                null, loaded.product(), loaded.analysis(), topFeatures,
                java.math.BigDecimal.valueOf(request.finalScore() == null ? 0.0 : request.finalScore()),
                java.math.BigDecimal.ZERO
        );
    }

    private ProductAndAnalysis loadProductAndAnalysis(String productId) {
        ProductId id = new ProductId(productId);
        ProductCatalog product = productCatalogRepository.findById(id)
                .orElseThrow(() -> productNotFound(productId));
        // 추천은 정규화 점수만 있어도 가능하다. INCI 분석은 상세에서 보여줄 수 있으면 좋은
        // 부가 정보이지 상세 진입의 조건이 아니다. 없는 상품도 기본 정보·구매 링크는 반환한다.
        ProductInciAnalysis analysis = inciAnalysisRepository.findByProductId(id)
                .orElse(null);
        Map<String, ProductEfficacyEffect> effectsByTarget = (analysis == null ? List.<ProductEfficacyEffect>of() : analysis.effects())
                .stream()
                .collect(Collectors.toMap(
                        ProductEfficacyEffect::target,
                        Function.identity(),
                        (first, ignored) -> first,
                        LinkedHashMap::new
                ));
        return new ProductAndAnalysis(product, analysis, effectsByTarget);
    }

    private List<RecommendationProductDetailResult.FeatureReason> buildTopFeatures(
            List<String> storedOrRequestedFeatures,
            Map<String, FeatureContributionSnapshot> contributions,
            Map<String, Double> skinScores,
            Map<String, ProductEfficacyEffect> effectsByTarget
    ) {
        List<String> storedFeatures = storedOrRequestedFeatures.stream()
                .filter(CONCERN_TARGETS::containsKey)
                .toList();
        List<String> matchedFeatures = storedFeatures.isEmpty()
                ? inferMatchedFeatures(skinScores, effectsByTarget)
                : storedFeatures;
        return matchedFeatures.stream()
                .limit(3)
                .map(feature -> featureReason(
                        feature,
                        skinScores.getOrDefault(feature + "_score", 0.0),
                        contributions.getOrDefault(
                                feature,
                                new FeatureContributionSnapshot(0.25, List.of())
                        ),
                        effectsByTarget
                ))
                .toList();
    }

    private RecommendationProductDetailResult assembleResult(
            UUID batchId,
            ProductCatalog product,
            ProductInciAnalysis analysis,
            List<RecommendationProductDetailResult.FeatureReason> topFeatures,
            java.math.BigDecimal finalScore,
            java.math.BigDecimal riskScore
    ) {
        List<RecommendationProductDetailResult.AnalyzedIngredient> analyzed =
                (analysis == null ? List.<com.seoulection.product.domain.entity.ProductIngredientAnalysis>of() : analysis.ingredients().parsed()).stream()
                        .map(ingredient ->
                                new RecommendationProductDetailResult.AnalyzedIngredient(
                                        ingredient.inciName(),
                                        ingredient.safetyScore(),
                                        ingredient.safetyLevel(),
                                        ingredient.isAllergen(),
                                        ingredient.allergenTypes(),
                                        ingredient.comedogenicityRating(),
                                        ingredient.irritancyPotential(),
                                        ingredient.pregnancySafe(),
                                        ingredient.found()
                                ))
                        .toList();
        List<ProductReviewResult> productReviews = productReviewJpaRepository
                .findAllByProductIdOrderByIdAsc(product.id())
                .stream().map(entity -> entity.toResult()).toList();
        List<YoutuberReviewResult> youtuberReviews = deduplicateCreatorReviews(
                youtuberReviewJpaRepository.findAllByProductIdOrderByIdAsc(product.id())
                        .stream().map(entity -> entity.toResult()).toList()
        );

        return new RecommendationProductDetailResult(
                batchId,
                product.id(),
                product.name(),
                product.brand(),
                product.category(),
                product.thumbnailUrl(),
                product.price(),
                product.content(),
                product.productUrl() == null ? null : product.productUrl().url(),
                product.productUrl() == null ? null : product.productUrl().domain(),
                finalScore,
                riskScore,
                analysis == null ? null : analysis.overallSafetyScore(),
                analysis == null ? null : analysis.inciCoverage(),
                topFeatures,
                new RecommendationProductDetailResult.Ingredients(
                        analysis == null ? List.of() : analysis.ingredients().declared(),
                        analyzed
                ),
                productReviews,
                youtuberReviews,
                summarizeReviews(productReviews, youtuberReviews)
        );
    }

    private void consumeGuestDetailQuota(String rateLimitKey) {
        RateLimiter.Decision decision = rateLimiter.tryConsume(
                "guest-recommend-detail:ip:" + rateLimitKey,
                guestDetailLimit,
                guestDetailWindow
        );
        if (!decision.allowed()) {
            throw new RateLimitExceededException(
                    "Product detail views are limited to %2$d times every %1$d days.".formatted(guestDetailWindow.toDays(), guestDetailLimit),
                    decision.retryAfter(),
                    "비회원 상세 조회 한도 초과: ip=%s, limit=%d".formatted(rateLimitKey, guestDetailLimit)
            );
        }
    }

    private record ProductAndAnalysis(
            ProductCatalog product,
            ProductInciAnalysis analysis,
            Map<String, ProductEfficacyEffect> effectsByTarget
    ) {
    }

    private ProductReviewSummaryResult summarizeReviews(
            List<ProductReviewResult> productReviews,
            List<YoutuberReviewResult> youtuberReviews
    ) {
        int positive = productReviews.stream().map(ProductReviewResult::positiveTagCount)
                .filter(java.util.Objects::nonNull).mapToInt(Integer::intValue).sum();
        int negative = productReviews.stream().map(ProductReviewResult::negativeTagCount)
                .filter(java.util.Objects::nonNull).mapToInt(Integer::intValue).sum();
        return new ProductReviewSummaryResult(
                (int) productReviews.stream()
                        .filter(review -> review.positiveTag() != null || review.negativeTag() != null)
                        .count(),
                positive, negative, positive + negative, youtuberReviews.size()
        );
    }

    /** 같은 크리에이터가 여러 번 언급해도 추천 상세에는 대표 리뷰 한 건만 표시한다. */
    private List<YoutuberReviewResult> deduplicateCreatorReviews(List<YoutuberReviewResult> reviews) {
        Map<String, YoutuberReviewResult> distinct = new LinkedHashMap<>();
        for (YoutuberReviewResult review : reviews) {
            String creator = review.youtuberName() == null || review.youtuberName().isBlank()
                    ? review.videoUrl()
                    : review.youtuberName().trim().toLowerCase(Locale.ROOT);
            if (creator != null && !creator.isBlank()) distinct.putIfAbsent(creator, review);
        }
        return List.copyOf(distinct.values());
    }

    private RecommendationProductDetailResult.FeatureReason featureReason(
            String feature,
            double skinScore,
            FeatureContributionSnapshot contribution,
            Map<String, ProductEfficacyEffect> effectsByTarget
    ) {
        List<String> targets = contribution == null || contribution.targets().isEmpty()
                ? CONCERN_TARGETS.getOrDefault(feature, List.of())
                : contribution.targets();
        List<RecommendationProductDetailResult.Effect> effects = targets.stream()
                .map(effectsByTarget::get)
                .filter(effect -> effect != null)
                .map(effect -> new RecommendationProductDetailResult.Effect(
                        effect.target(),
                        EffectDescriptions.describe(effect.target()),
                        effect.compositeStrength(),
                        effect.bestEvidenceLevel(),
                        effect.contributingIngredients()
                ))
                .toList();

        return new RecommendationProductDetailResult.FeatureReason(
                feature,
                skinScore,
                contribution == null ? 0.0 : contribution.contribution(),
                effects
        );
    }

    /**
     * 예전 추천 배치는 matched_features를 저장하지 않아도, 당시 피부 리포트와 제품 효능은 남아
     * 있다. 두 데이터를 교차해 필요도가 높은 순으로 상세 근거를 복원한다.
     */
    private List<String> inferMatchedFeatures(
            Map<String, Double> skinScores,
            Map<String, ProductEfficacyEffect> effectsByTarget
    ) {
        return CONCERN_TARGETS.entrySet().stream()
                .filter(entry -> entry.getValue().stream().anyMatch(effectsByTarget::containsKey))
                .sorted(java.util.Comparator.comparingDouble(entry ->
                        skinScores.getOrDefault(entry.getKey() + "_score", 1.0)))
                .map(Map.Entry::getKey)
                .limit(3)
                .toList();
    }

    private RecommendationHistoryException recommendationNotFound(
            UUID batchId,
            String productId
    ) {
        return new RecommendationHistoryException(
                RecommendationHistoryException.Reason.RECOMMENDATION_BATCH_NOT_FOUND,
                "추천 배치 또는 상품 없음 batchId="
                        + batchId
                        + ", productId="
                        + productId
        );
    }

    private Map<String, FeatureContributionSnapshot> extractContributions(
            Map<String, Object> scoreDetail
    ) {
        Object raw = scoreDetail.get("feature_contributions");
        if (!(raw instanceof List<?> values)) {
            return Map.of();
        }

        Map<String, FeatureContributionSnapshot> contributions = new LinkedHashMap<>();
        for (Object value : values) {
            if (!(value instanceof Map<?, ?> entry)) {
                continue;
            }
            Object featureValue = entry.get("feature");
            Object contributionValue = entry.get("contribution");
            if (!(featureValue instanceof String feature)
                    || !(contributionValue instanceof Number contribution)) {
                continue;
            }

            List<String> targets = new ArrayList<>();
            Object targetsValue = entry.get("targets");
            if (targetsValue instanceof List<?> targetValues) {
                targetValues.stream()
                        .filter(String.class::isInstance)
                        .map(String.class::cast)
                        .forEach(targets::add);
            }
            contributions.put(
                    feature,
                    new FeatureContributionSnapshot(
                            contribution.doubleValue(),
                            List.copyOf(targets)
                    )
            );
        }
        return contributions;
    }

    private ProductException productNotFound(String productId) {
        return new ProductException(
                ProductException.Reason.PRODUCT_NOT_FOUND,
                "INCI 분석 포함 상품 없음 productId=" + productId
        );
    }

    private record FeatureContributionSnapshot(
            double contribution,
            List<String> targets
    ) {
    }
}
