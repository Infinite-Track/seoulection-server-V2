package com.seoulection.product.application.service;

import com.seoulection.product.application.client.RecommendationClient;
import com.seoulection.product.application.ProductCatalogCursorCodec;
import com.seoulection.product.application.dto.ProductCatalogItemResult;
import com.seoulection.product.application.dto.ProductCatalogSliceResult;
import com.seoulection.product.application.dto.ProductDetailResult;
import com.seoulection.product.application.dto.ProductRecommendResult;
import com.seoulection.product.application.dto.RecommendationRequest;
import com.seoulection.product.domain.entity.ProductCatalog;
import com.seoulection.product.domain.entity.ProductCatalogSummary;
import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.product.domain.repository.ProductCatalogRepository;
import com.seoulection.product.domain.vo.ProductCatalogCursor;
import com.seoulection.product.domain.vo.ProductCatalogSearchCondition;
import com.seoulection.product.domain.vo.ProductId;
import com.seoulection.recommendation.application.RecommendationHistoryService;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.repository.SkinReportRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ProductService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 50;

    private final SkinReportRepository skinReportRepository;
    private final RecommendationClient recommendationClient;
    private final ProductCatalogRepository productCatalogRepository;
    private final RecommendationHistoryService recommendationHistoryService;
    private final ProductCatalogCursorCodec productCatalogCursorCodec;

    public ProductCatalogSliceResult getProducts(
            String name,
            String brand,
            String category,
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

        ProductCatalogCursor cursor = productCatalogCursorCodec.decode(encodedCursor);
        List<ProductCatalogSummary> fetched = productCatalogRepository.search(
                new ProductCatalogSearchCondition(
                        normalize(name),
                        normalize(brand),
                        normalize(category)
                ),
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
            nextCursor = productCatalogCursorCodec.encode(
                    new ProductCatalogCursor(last.id())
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

    public ProductRecommendResult recommend(Long userId, Long skinReportId, Integer limit) {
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

        UUID batchId = UUID.randomUUID();
        RecommendationRequest request = new RecommendationRequest(
                batchId,
                userId,
                skinReport.id(),
                skinReport.skinTypeCode(),
                skinReport.categories(),
                limit == null ? 5 : limit
        );

        ProductRecommendResult recommendation = recommendationClient.recommend(request);
        ProductRecommendResult result = new ProductRecommendResult(
                batchId,
                recommendation.userId(),
                recommendation.results()
        );
        recommendationHistoryService.record(batchId, userId, skinReportId, result);
        return result;
    }

    public ProductDetailResult getProduct(String productId) {
        ProductCatalog product = productCatalogRepository.findById(new ProductId(productId))
                .orElseThrow(() -> new ProductException(
                        ProductException.Reason.PRODUCT_NOT_FOUND,
                        "productId=" + productId
                ));
        return ProductDetailResult.from(product);
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim();
    }
}
