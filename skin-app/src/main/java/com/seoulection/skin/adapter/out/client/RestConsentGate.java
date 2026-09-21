package com.seoulection.skin.adapter.out.client;

import com.seoulection.configuration.security.ServiceKeyFilter;
import com.seoulection.skin.application.port.out.ConsentGate;
import com.seoulection.skin.domain.exception.ConsentNotSatisfiedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;

/**
 * identity 서비스에 동의 여부를 물어보는 어댑터.
 *
 * <p>이 파일이 <b>서비스 경계를 넘는 유일한 동기 호출</b>이다(research.md R8).
 * 호출 지점이 하나뿐이라 서킷 브레이커를 두지 않는다 — 짧은 타임아웃과 fail-closed 로 충분하다.
 *
 * <p>🔴 <b>확인에 실패하면 분석을 진행시키지 않는다.</b> fail-open 이면 identity 장애가 곧
 * "동의 없는 유료 외부 호출"이 된다(FR-017).
 *
 * <p>⚠️ <b>재시도하지 않는다.</b> identity 가 흔들릴 때 재시도는 부하만 키운다. 사용자가 다시 누르면 된다.
 *
 * <p><b>사용자 토큰이 아니라 서비스 키로 부른다</b>(2026-09-17). 예전에는 들어온 요청의 {@code Authorization} 을 그대로
 * 복사해 identity 의 공개 API({@code /api/v1/users/me/consents})를 불렀다 — skin 이 사용자 토큰을 들고 다닐 이유를 없앤다.
 * 대상 userId 는 게이트웨이가 검증한 신원(헤더)에서 온 값이다.
 */
@Component
public class RestConsentGate implements ConsentGate {

    private static final Logger log = LoggerFactory.getLogger(RestConsentGate.class);

    private final RestClient restClient;

    // ⚠️ RestClient.Builder 를 주입받지 말 것 — Boot 4 모듈화로 그 빈이 항상 있지는 않다
    //    ("No qualifying bean of type RestClient$Builder", 2026-09-01 실측).
    //    직접 만들면 의존이 하나 줄고 타임아웃을 여기서 확실히 건다.
    /**
     * @param serviceKey identity 의 내부 API 가 요구하는 서비스 키(ServiceKeyFilter). 비어 있으면 identity 가 403 을 주고,
     *                   그 실패는 "확인 불가"로 분류되어 분석이 전부 거부된다(fail-closed) — 조용히 통과하지 않는다.
     */
    public RestConsentGate(@Value("${app.identity.base-url}") String baseUrl,
                           @Value("${app.identity.timeout:2s}") Duration timeout,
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
        if (serviceKey == null || serviceKey.isBlank()) {
            log.warn("서비스 키(app.service-api-key)가 비어 있다 — identity 동의 확인이 403 이 되어 피부 분석이 전부 거부된다.");
        }
    }

    @Override
    public void requireSkinAnalysisConsents(Long userId) {
        Boolean satisfied;
        try {
            Map<?, ?> response = restClient.get()
                    .uri("/internal/v1/users/{userId}/consents/skin-analysis", userId)
                    .retrieve()
                    .body(Map.class);
            if (response == null || !(response.get("allRequiredForSkinAnalysis") instanceof Boolean value)) {
                // 필드가 없거나 타입이 다르면 "동의 안 함"이 아니라 계약 위반이다 — 확인 불가로 다룬다.
                throw new IllegalStateException("동의 확인 응답에 allRequiredForSkinAnalysis(boolean)가 없다: " + response);
            }
            satisfied = value;
        } catch (RuntimeException e) {
            // 네트워크 오류·타임아웃·4xx(키 불일치 403 포함)·5xx·계약 위반 — 어느 쪽이든 "확인하지 못했다"이다.
            log.error("동의 확인 실패 — 분석을 진행하지 않는다. userId={}", userId, e);
            throw ConsentNotSatisfiedException.unavailable(e);
        }
        if (!satisfied) {
            throw ConsentNotSatisfiedException.missing();
        }
    }
}
