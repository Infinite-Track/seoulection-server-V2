package com.seoulection.product.infrastructure.recommendation;

import com.seoulection.configuration.security.ServiceKeyFilter;
import com.seoulection.product.application.port.out.FirstPickProductReader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * recommendation-app 의 내부 API({@code POST /internal/v1/recommendations/first-picks})에 묻는 어댑터.
 *
 * <p>🔴 <b>fail-open 이다</b> — skin 의 {@code RestConsentGate}(fail-closed)와 반대다. 저쪽은 확인 실패가
 * "동의 없는 유료 호출"로 이어지지만, 여기서 실패하면 잃는 것은 홈 카드의 "추천됨" 배지뿐이다. 추천 서버가
 * 느리거나 죽었다고 홈(공개·비회원도 보는 첫 화면)이 같이 죽으면 안 된다. 그래서 타임아웃을 짧게 잡고,
 * 어떤 실패든 빈 집합으로 떨어뜨린다.
 *
 * <p>⚠️ 재시도하지 않는다. 홈은 자주 불리는 화면이라 재시도는 흔들리는 추천 서버에 부하만 더한다.
 * <p>⚠️ 비회원(userId null)·빈 목록은 호출하지 않는다 — 홈 트래픽의 대부분이 여기서 걸러진다.
 */
@Component
public class RestFirstPickProductReader implements FirstPickProductReader {

    private static final Logger log = LoggerFactory.getLogger(RestFirstPickProductReader.class);

    private final RestClient restClient;

    // ⚠️ RestClient.Builder 를 주입받지 말 것 — Boot 4 모듈화로 그 빈이 항상 있지는 않다(skin RestConsentGate 주석 참조).
    public RestFirstPickProductReader(@Value("${app.recommendation.base-url}") String baseUrl,
                                      @Value("${app.recommendation.timeout:1s}") Duration timeout,
                                      @Value("${app.service-api-key:}") String serviceKey) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) timeout.toMillis());
        factory.setReadTimeout((int) timeout.toMillis());
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .defaultHeader(ServiceKeyFilter.HEADER, serviceKey)
                .build();
    }

    @Override
    public Set<String> findFirstPickProductIds(Long userId, Collection<String> productIds) {
        if (userId == null || productIds == null || productIds.isEmpty()) {
            return Set.of();
        }
        try {
            Map<?, ?> response = restClient.post()
                    .uri("/internal/v1/recommendations/first-picks")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("user_id", userId, "product_ids", List.copyOf(productIds)))
                    .retrieve()
                    .body(Map.class);
            if (response == null || !(response.get("product_ids") instanceof List<?> ids)) {
                throw new IllegalStateException("first-picks 응답에 product_ids(list)가 없다: " + response);
            }
            return ids.stream().map(String::valueOf).collect(Collectors.toUnmodifiableSet());
        } catch (RuntimeException e) {
            // 네트워크 오류·타임아웃·4xx(키 불일치 403 포함)·5xx·계약 위반 — 어느 쪽이든 "추천 표시 없이" 홈을 그린다.
            log.warn("첫 추천 상품 확인 실패 — 추천 표시 없이 홈을 그린다. userId={} cause={}", userId, e.toString());
            return Set.of();
        }
    }
}
