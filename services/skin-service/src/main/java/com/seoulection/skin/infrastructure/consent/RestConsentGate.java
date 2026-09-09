package com.seoulection.skin.infrastructure.consent;

import com.seoulection.skin.application.ConsentGate;
import com.seoulection.skin.domain.exception.ConsentNotSatisfiedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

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
 */
@Component
public class RestConsentGate implements ConsentGate {

    private static final Logger log = LoggerFactory.getLogger(RestConsentGate.class);

    private final RestClient restClient;

    // ⚠️ RestClient.Builder 를 주입받지 말 것 — Boot 4 모듈화로 그 빈이 항상 있지는 않다
    //    ("No qualifying bean of type RestClient$Builder", 2026-09-01 실측).
    //    직접 만들면 의존이 하나 줄고 타임아웃을 여기서 확실히 건다.
    public RestConsentGate(@Value("${app.identity.base-url}") String baseUrl,
                           @Value("${app.identity.timeout:2s}") Duration timeout) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) timeout.toMillis());
        factory.setReadTimeout((int) timeout.toMillis());
        this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    @Override
    public void requireSkinAnalysisConsents(Long userId) {
        Boolean satisfied;
        try {
            var attributes = (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
            String authorization = attributes.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
            if (authorization == null || !authorization.startsWith("Bearer ")) {
                throw new IllegalStateException("Consent lookup requires the authenticated user's bearer token");
            }
            Map<?, ?> response = restClient.get()
                    .uri("/api/v1/users/me/consents")
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .retrieve()
                    .body(Map.class);
            satisfied = response != null && Boolean.TRUE.equals(response.get("allRequiredForSkinAnalysis"));
        } catch (RuntimeException e) {
            // 네트워크 오류·타임아웃·5xx — 어느 쪽이든 "확인하지 못했다"이다.
            log.error("동의 확인 실패 — 분석을 진행하지 않는다. userId={}", userId, e);
            throw ConsentNotSatisfiedException.unavailable(e);
        }
        if (!Boolean.TRUE.equals(satisfied)) {
            throw ConsentNotSatisfiedException.missing();
        }
    }
}
