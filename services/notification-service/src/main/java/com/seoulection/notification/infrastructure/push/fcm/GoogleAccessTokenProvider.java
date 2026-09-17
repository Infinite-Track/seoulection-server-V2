package com.seoulection.notification.infrastructure.push.fcm;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

/**
 * 서비스 계정으로 <b>Google OAuth 액세스 토큰</b>을 받아 캐시한다 — JWT Bearer Grant(RFC 7523).
 *
 * <p>흐름: 개인키로 서명한 JWT(assertion)를 {@code token_uri} 에 보내고 1시간짜리 액세스 토큰을 받는다.
 * FCM 호출은 그 토큰을 {@code Authorization: Bearer} 로 싣는다.
 *
 * <p>⚠️ firebase-admin SDK 를 쓰지 않고 직접 하는 이유: SDK 가 Jackson 2 와 grpc·netty·firestore 등 99개 jar 를
 * 끌고 온다(bootJar 69MB → 129MB, research.md R9). 필요한 건 서명 한 번과 POST 한 번이고,
 * 서명은 이미 클래스패스에 있는 Nimbus 가 한다.
 */
class GoogleAccessTokenProvider {

    static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
    static final String GRANT_TYPE = "urn:ietf:params:oauth:grant-type:jwt-bearer";

    /** assertion 의 수명. Google 이 허용하는 최대치가 1시간이다. */
    static final Duration ASSERTION_LIFETIME = Duration.ofHours(1);

    /**
     * 만료 이만큼 전에 미리 갱신한다. 만료 시각에 딱 맞추면 FCM 으로 가는 도중에 만료돼 401 이 난다
     * (서버 간 시계 차이도 흡수한다).
     */
    static final Duration REFRESH_MARGIN = Duration.ofMinutes(5);

    private final ServiceAccount account;
    private final RestClient restClient;
    private final Clock clock;
    private final RSASSASigner signer;

    /** guarded by this */
    private AccessToken cached;

    GoogleAccessTokenProvider(ServiceAccount account, RestClient restClient, Clock clock) {
        this.account = account;
        this.restClient = restClient;
        this.clock = clock;
        this.signer = new RSASSASigner(account.privateKey());
    }

    /** 유효한 액세스 토큰. 실패하면 런타임 예외 — 발송기는 이를 일시적 실패로 다룬다. */
    synchronized String token() {
        Instant now = clock.instant();
        if (cached == null || !now.isBefore(cached.expiresAt().minus(REFRESH_MARGIN))) {
            cached = fetch(now);
        }
        return cached.value();
    }

    /**
     * FCM 이 토큰을 거절했을 때(401) 캐시를 버린다.
     *
     * <p>⚠️ <b>거절된 그 토큰일 때만</b> 버린다. 다른 스레드가 이미 새 토큰으로 바꿔 놓았다면
     * 그걸 버리면 토큰 서버를 한 번 더 부르게 된다.
     */
    synchronized void invalidate(String rejected) {
        if (cached != null && cached.value().equals(rejected)) {
            cached = null;
        }
    }

    private AccessToken fetch(Instant now) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", GRANT_TYPE);
        form.add("assertion", signAssertion(now));

        TokenResponse response = restClient.post()
                .uri(account.tokenUri())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(TokenResponse.class);
        if (response == null || response.accessToken() == null || response.expiresIn() == null) {
            throw new IllegalStateException("OAuth 토큰 응답에 access_token/expires_in 이 없다");
        }
        // ⚠️ 만료 기준은 요청 전에 잰 now 다 — 응답을 기다린 시간만큼 보수적으로 잡힌다.
        return new AccessToken(response.accessToken(), now.plusSeconds(response.expiresIn()));
    }

    private String signAssertion(Instant now) {
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                .type(JOSEObjectType.JWT)
                .keyID(account.privateKeyId())
                .build();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(account.clientEmail())
                .audience(account.tokenUri().toString())
                .claim("scope", SCOPE)
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plus(ASSERTION_LIFETIME)))
                .build();
        SignedJWT jwt = new SignedJWT(header, claims);
        try {
            jwt.sign(signer);
        } catch (JOSEException e) {
            throw new IllegalStateException("OAuth assertion 서명 실패", e);
        }
        return jwt.serialize();
    }

    private record AccessToken(String value, Instant expiresAt) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TokenResponse(
            @JsonProperty("access_token") String accessToken,
            @JsonProperty("expires_in") Long expiresIn
    ) {
    }
}
