package com.seoulection.notification.adapter.out.client;

import com.seoulection.configuration.security.ServiceKeyFilter;
import com.seoulection.notification.application.port.out.NotificationAudience;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;

/**
 * identity 에 <b>알림 수신에 동의한 사용자</b>를 물어본다.
 *
 * <p>🔴 동의는 identity 가 소유한다(명세 A-15). 여기에 복제하면 기록이 두 곳에 생겨 어느 쪽이 진실인지 갈린다.
 */
@Component
public class RestNotificationAudience implements NotificationAudience {

    private final RestClient restClient;

    /**
     * @param serviceKey identity 의 내부 API 가 요구하는 서비스 키(ServiceKeyFilter). 비어 있으면 identity 가 403 을 준다 —
     *                   그 실패는 아래 {@code retrieve()} 가 예외로 던져 "대상 없음"으로 뭉개지지 않는다.
     */
    public RestNotificationAudience(@Value("${app.identity.base-url}") String baseUrl,
                                    @Value("${app.identity.timeout:3s}") Duration timeout,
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
     * 응답은 {@code ApiResponse} 로 감싸지 않은 userId 배열이다({@code [1, 5, 9]}, 계약 "identity → notification").
     *
     * <p>⚠️ 실패를 빈 목록으로 뭉개지 말 것 — "아무도 동의 안 함"({@code 200 []})과 "물어보지 못함"은 다르다.
     * 4xx·5xx·타임아웃은 {@code retrieve()} 가 예외로 던지고, 본문이 비어 있는 200 도 여기서 실패로 다룬다.
     */
    @Override
    public List<Long> notifiableUserIds() {
        List<Long> ids = restClient.get()
                .uri("/internal/v1/users/notifiable")
                .retrieve()
                .body(new ParameterizedTypeReference<List<Long>>() {
                });
        if (ids == null) {
            throw new IllegalStateException("수신 대상 조회가 빈 본문을 돌려줬다 — '대상 없음'([])과 구분할 수 없다");
        }
        return List.copyOf(ids);
    }
}
