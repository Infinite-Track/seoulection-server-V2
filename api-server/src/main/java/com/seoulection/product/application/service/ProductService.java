package com.seoulection.product.application.service;

import com.seoulection.product.application.client.RecommendationClient;
import com.seoulection.product.application.dto.ProductDetailResult;
import com.seoulection.product.application.dto.ProductRecommendResult;
import com.seoulection.product.application.dto.RecommendationRequest;
import com.seoulection.product.domain.entity.Product;
import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.product.domain.repository.ProductRepository;
import com.seoulection.product.domain.vo.ProductId;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.repository.SkinReportRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ProductService {

    private final SkinReportRepository skinReportRepository;
    private final RecommendationClient recommendationClient;
    private final ProductRepository productRepository;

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

        RecommendationRequest request = new RecommendationRequest(
                userId,
                skinReport.id(),
                skinReport.skinTypeCode(),
                skinReport.categories(),
                limit == null ? 5 : limit
        );

        return recommendationClient.recommend(request);
    }

    public ProductDetailResult getProduct(String productId) {
        Product product = productRepository.findById(new ProductId(productId))
                .orElseThrow(() -> new ProductException(
                        ProductException.Reason.PRODUCT_NOT_FOUND,
                        "productId=" + productId
                ));
        return ProductDetailResult.from(product);
    }
}
