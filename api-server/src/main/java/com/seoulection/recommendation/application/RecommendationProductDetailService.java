package com.seoulection.recommendation.application;

import com.seoulection.product.domain.entity.ProductCatalog;
import com.seoulection.product.domain.entity.ProductEfficacyEffect;
import com.seoulection.product.domain.entity.ProductInciAnalysis;
import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.product.domain.repository.ProductCatalogRepository;
import com.seoulection.product.domain.repository.ProductInciAnalysisRepository;
import com.seoulection.product.domain.vo.ProductId;
import com.seoulection.recommendation.application.dto.RecommendationProductDetailResult;
import com.seoulection.recommendation.domain.entity.RecommendationBatch;
import com.seoulection.recommendation.domain.entity.RecommendationItem;
import com.seoulection.recommendation.domain.exception.RecommendationHistoryException;
import com.seoulection.recommendation.domain.repository.RecommendationHistoryRepository;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.repository.SkinReportRepository;
import com.seoulection.skin.domain.vo.CategoryScore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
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
                    "dark_circle",
                    List.of(
                            "anti_hyperpigmentation",
                            "brightening",
                            "antioxidant",
                            "photoprotection"
                    )
            ),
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

        ProductId id = new ProductId(productId);
        ProductCatalog product = productCatalogRepository.findById(id)
                .orElseThrow(() -> productNotFound(productId));
        ProductInciAnalysis analysis = inciAnalysisRepository.findByProductId(id)
                .orElseThrow(() -> productNotFound(productId));

        Map<String, ProductEfficacyEffect> effectsByTarget = analysis.effects()
                .stream()
                .collect(Collectors.toMap(
                        ProductEfficacyEffect::target,
                        Function.identity(),
                        (first, ignored) -> first,
                        LinkedHashMap::new
                ));
        Map<String, FeatureContributionSnapshot> contributions =
                extractContributions(item.scoreDetail());

        List<RecommendationProductDetailResult.FeatureReason> topFeatures =
                item.matchedFeatures().stream()
                        .limit(3)
                        .map(feature -> featureReason(
                                feature,
                                skinScores.getOrDefault(feature + "_score", 0.0),
                                contributions.get(feature),
                                effectsByTarget
                        ))
                        .toList();

        List<RecommendationProductDetailResult.AnalyzedIngredient> analyzed =
                analysis.ingredients().parsed().stream()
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

        return new RecommendationProductDetailResult(
                batchId,
                product.id(),
                product.name(),
                product.brand(),
                product.category(),
                product.thumbnailUrl(),
                product.productUrl() == null ? null : product.productUrl().url(),
                product.productUrl() == null ? null : product.productUrl().domain(),
                item.finalScore(),
                item.riskScore(),
                analysis.overallSafetyScore(),
                analysis.inciCoverage(),
                topFeatures,
                new RecommendationProductDetailResult.Ingredients(
                        analysis.ingredients().declared(),
                        analyzed
                )
        );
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
