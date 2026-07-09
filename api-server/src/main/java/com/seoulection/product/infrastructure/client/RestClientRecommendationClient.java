package com.seoulection.product.infrastructure.client;

import com.seoulection.product.application.client.RecommendationClient;
import com.seoulection.product.application.dto.ProductRecommendResult;
import com.seoulection.product.application.dto.RecommendationRequest;
import com.seoulection.product.domain.exception.ProductException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class RestClientRecommendationClient implements RecommendationClient {

    private final RestClient restClient;

    public RestClientRecommendationClient(
            @Value("${recommendation-server.base-url:http://localhost:8000}") String baseUrl
    ) {
        this.restClient = RestClient.create(baseUrl);
    }

    @Override
    public ProductRecommendResult recommend(RecommendationRequest request) {
        try {
            return restClient.post()
                    .uri("/recommendations")
                    .body(request)
                    .retrieve()
                    .body(ProductRecommendResult.class);
        } catch (RestClientException e) {
            throw new ProductException(
                    ProductException.Reason.RECOMMENDATION_UNAVAILABLE,
                    "추천 서버 호출 실패",
                    e
            );
        }
    }
}
