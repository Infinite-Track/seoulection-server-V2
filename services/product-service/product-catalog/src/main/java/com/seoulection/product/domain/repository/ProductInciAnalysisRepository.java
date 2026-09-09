package com.seoulection.product.domain.repository;

import com.seoulection.product.domain.entity.ProductInciAnalysis;
import com.seoulection.product.domain.vo.ProductId;

import java.util.Optional;

public interface ProductInciAnalysisRepository {

    Optional<ProductInciAnalysis> findByProductId(ProductId productId);
}
