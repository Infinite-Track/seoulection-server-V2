package com.seoulection.notification.infrastructure.client;

import com.seoulection.notification.application.port.NewProductFeed;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * 상품 서비스의 <b>내부 API</b>로 신규 상품을 물어본다.
 *
 * <p>🔴 상품 테이블을 직접 조회하지 않는다(FR-023a). 상품 스키마가 바뀌면 그 서비스가 알아서 대응하고,
 * 이쪽은 계약(이 API)만 본다.
 *
 * <p>⚠️ 이 경로는 <b>게이트웨이에 라우팅하지 않는다.</b> 외부에서 닿으면 아직 공개하지 않은 상품이 새어나간다.
 */
@Component
public class RestNewProductFeed implements NewProductFeed {

    private final RestClient restClient;

    // ⚠️ RestClient.Builder 를 주입받지 말 것 — Boot 4 에서 그 빈이 항상 있지는 않다(2026-09-01 실측).
    public RestNewProductFeed(@Value("${app.product.base-url}") String baseUrl,
                              @Value("${app.product.timeout:3s}") Duration timeout) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) timeout.toMillis());
        factory.setReadTimeout((int) timeout.toMillis());
        this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    @Override
    public List<NewProduct> createdAfter(Instant since, int limit) {
        // 실패는 그대로 던진다 — 호출자가 체크포인트를 전진시키지 않도록 해야 한다.
        // ⚠️ 빈 목록으로 삼키면 그 구간의 상품이 영원히 안 알려진다.
        List<NewProduct> found = restClient.get()
                .uri("/internal/v1/products/created-after?since={since}&limit={limit}", since, limit)
                .retrieve()
                .body(new ParameterizedTypeReference<List<NewProduct>>() {
                });
        return found == null ? List.of() : found;
    }
}
