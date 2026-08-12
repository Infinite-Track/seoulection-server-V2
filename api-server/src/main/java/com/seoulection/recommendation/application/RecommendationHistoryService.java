package com.seoulection.recommendation.application;

import com.seoulection.product.application.dto.ProductScoreResult;
import com.seoulection.recommendation.application.dto.RecommendationHistoryItemResult;
import com.seoulection.recommendation.application.dto.RecommendationHistoryPageResult;
import com.seoulection.recommendation.domain.entity.RecommendationItem;
import com.seoulection.recommendation.domain.entity.RecommendationItemEntry;
import com.seoulection.recommendation.domain.exception.RecommendationHistoryException;
import com.seoulection.recommendation.domain.repository.RecommendationHistoryRepository;
import com.seoulection.recommendation.domain.vo.RecommendationHistoryCursor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class RecommendationHistoryService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 50;

    private final RecommendationHistoryRepository repository;
    private final RecommendationHistoryCursorCodec cursorCodec;
    private final String algorithmVersion;

    public RecommendationHistoryService(
            RecommendationHistoryRepository repository,
            RecommendationHistoryCursorCodec cursorCodec,
            @Value("${recommendation.algorithm-version:v2}") String algorithmVersion
    ) {
        this.repository = repository;
        this.cursorCodec = cursorCodec;
        this.algorithmVersion = algorithmVersion;
    }

    /**
     * 지금 막 계산된 추천 결과를 유저에게 추천된 개별 상품 row로 저장한다. 배치 껍데기를 먼저
     * 만들어두지 않으므로, 상품이 0개면 그냥 아무 row도 생기지 않는다 — 존재하지 않는 id를
     * 클라이언트에 내려줄 방법 자체가 없다.
     */
    @Transactional
    public List<RecommendationItem> record(
            Long userId,
            Long skinReportId,
            String algorithm,
            List<ProductScoreResult> productResults
    ) {
        Instant recommendedAt = Instant.now();
        String resolvedAlgorithm = Optional.ofNullable(algorithm).orElse(algorithmVersion);

        List<RecommendationItem> items = new ArrayList<>();
        List<ProductScoreResult> results = productResults == null ? List.of() : productResults;
        for (ProductScoreResult product : results) {
            if (product.productId() == null || product.productId().isBlank()) {
                continue;
            }
            items.add(toItem(
                    userId, skinReportId, resolvedAlgorithm, recommendedAt,
                    items.size() + 1, product
            ));
        }

        if (items.isEmpty()) {
            return List.of();
        }
        return repository.save(items);
    }

    public RecommendationHistoryPageResult getHistory(
            Long userId,
            String encodedCursor,
            Integer requestedSize
    ) {
        int size = requestedSize == null ? DEFAULT_PAGE_SIZE : requestedSize;
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new RecommendationHistoryException(
                    RecommendationHistoryException.Reason.INVALID_PAGE_SIZE,
                    "추천 이력 size 범위 초과 size=" + size
            );
        }

        RecommendationHistoryCursor cursor = cursorCodec.decode(encodedCursor);
        List<RecommendationItemEntry> fetched = repository.findItemsByUserId(
                userId,
                cursor,
                size + 1
        );

        boolean hasNext = fetched.size() > size;
        List<RecommendationItemEntry> pageEntries = hasNext
                ? new ArrayList<>(fetched.subList(0, size))
                : fetched;

        String nextCursor = null;
        if (hasNext && !pageEntries.isEmpty()) {
            RecommendationItem last = pageEntries.get(pageEntries.size() - 1).item();
            nextCursor = cursorCodec.encode(
                    new RecommendationHistoryCursor(last.recommendedAt(), last.id())
            );
        }

        return new RecommendationHistoryPageResult(
                pageEntries.stream()
                        .map(RecommendationHistoryItemResult::from)
                        .toList(),
                nextCursor,
                hasNext
        );
    }

    private RecommendationItem toItem(
            Long userId,
            Long skinReportId,
            String algorithmVersion,
            Instant recommendedAt,
            int rank,
            ProductScoreResult product
    ) {
        return new RecommendationItem(
                null,
                userId,
                skinReportId,
                algorithmVersion,
                recommendedAt,
                product.productId(),
                rank,
                product.brand(),
                product.category(),
                score(product.finalScore()),
                score(product.riskPenalty()),
                product.matchedFeatures(),
                scoreDetail(product)
        );
    }

    private java.util.Map<String, Object> scoreDetail(ProductScoreResult product) {
        java.util.Map<String, Object> detail = new java.util.LinkedHashMap<>();
        detail.put("match_score", product.matchScore());
        detail.put("dot_product", product.dotProduct());
        detail.put("cosine_similarity", product.cosineSimilarity());
        detail.put("need_weighted_product_strength", product.needWeightedProductStrength());
        detail.put("skin_type_score", product.skinTypeScore());
        detail.put("risk_penalty", product.riskPenalty());
        detail.put("filtered", product.filtered());
        detail.put("filter_reasons", product.filterReasons() == null ? List.of() : product.filterReasons());
        detail.put(
                "feature_contributions",
                product.featureContributions() == null
                        ? List.of()
                        : product.featureContributions()
        );
        return detail;
    }

    private BigDecimal score(double value) {
        return BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP);
    }
}
