package com.seoulection.notification.adapter.out.client;

import com.seoulection.configuration.security.ServiceKeyFilter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.seoulection.notification.application.port.out.NewProductFeed;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * 상품 서비스의 <b>내부 API</b>로 신규 상품을 물어본다.
 * 계약 원문: {@code specs/006-gateway-msa-split/contracts/notification-feeds.md} "product → notification".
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
    // serviceKey: product 의 내부 API(/internal/**)가 요구하는 서비스 키(ServiceKeyFilter). 비면 product 가 403 을 준다 —
    // 그 실패는 createdAfter 가 예외로 던져 체크포인트가 전진하지 않는다(빈 결과로 삼키지 않는다).
    public RestNewProductFeed(@Value("${app.product.base-url}") String baseUrl,
                              @Value("${app.product.timeout:3s}") Duration timeout,
                              @Value("${app.service-api-key:}") String serviceKey) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) timeout.toMillis());
        factory.setReadTimeout((int) timeout.toMillis());
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                // 헤더 이름은 받는 쪽 필터의 상수를 그대로 쓴다 — 문자열을 양쪽에 적으면 오타 하나로 403 이 난다.
                .defaultHeader(ServiceKeyFilter.HEADER, serviceKey)
                .build();
    }

    /**
     * 실패(4xx·5xx·타임아웃·계약 위반)는 전부 예외로 던진다 — 호출자가 체크포인트를 전진시키지 않도록 해야 한다.
     * ⚠️ 빈 결과로 삼키면 그 구간의 상품이 영원히 안 알려진다(계약 "호출자 규칙" 3).
     *
     * <p>{@code since} 는 {@code Instant.toString()} 그대로 보낸다 — 항상 {@code Z} 표기라 쿼리스트링의
     * {@code +} 가 공백으로 풀리는 문제가 없다(계약 "요청" 참조).
     */
    @Override
    public NewProductBatch createdAfter(Instant since, int limit) {
        FeedResponse body = restClient.get()
                .uri("/internal/v1/products/created-after?since={since}&limit={limit}", since.toString(), limit)
                .retrieve()
                .body(FeedResponse.class);
        if (body == null) {
            throw new IllegalStateException("신규 상품 피드가 빈 본문을 돌려줬다 — 체크포인트를 옮기지 않는다");
        }
        return body.toBatch();
    }

    /**
     * 응답 형식(product {@code NewProductFeedResponse} 와 필드명이 곧 계약이다).
     *
     * <p>⚠️ 포트의 record 에 직접 매핑하지 않는다 — 역직렬화 애너테이션이 application 계층으로 새고,
     * 상대가 필드를 <b>추가</b>하는 것만으로 이쪽이 깨지면 안 된다({@code ignoreUnknown}, #4b).
     * {@code totalCount} 를 래퍼로 받는 이유: 필드가 빠진 응답이 조용히 0("새 상품 없음")이 되지 않게 한다.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record FeedResponse(Long totalCount, Instant until, List<Item> items) {

        NewProductBatch toBatch() {
            if (totalCount == null) {
                throw new IllegalArgumentException("신규 상품 피드 응답에 totalCount 가 없다");
            }
            List<NewProduct> products = items == null ? null
                    : items.stream().map(Item::toProduct).toList();
            return new NewProductBatch(totalCount, until, products); // until·items 누락은 여기서 거부된다
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Item(String productId, String asin, String name, String brand, Instant createdAt) {

        NewProduct toProduct() {
            return new NewProduct(productId, asin, name, brand, createdAt);
        }
    }
}
