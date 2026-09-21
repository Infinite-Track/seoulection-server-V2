package com.seoulection.product.application.port.out;

import com.seoulection.product.domain.entity.ProductAnalysis;
import com.seoulection.product.domain.vo.ProductId;

public interface ProductAnalysisRepository {
    ProductAnalysis findByProductId(ProductId productId);
}
