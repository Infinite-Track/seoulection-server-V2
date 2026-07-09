package com.seoulection.product.application.client;

import com.seoulection.product.application.dto.ProductRecommendResult;
import com.seoulection.product.application.dto.RecommendationRequest;

public interface RecommendationClient {

    ProductRecommendResult recommend(RecommendationRequest request);
}
