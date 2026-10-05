package com.seoulection.identity.auth.adapter.out.token;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.seoulection.configuration.security.UnauthenticatedException;
import com.seoulection.identity.auth.application.port.out.AppleAccountRevoker;
import com.seoulection.identity.auth.application.port.out.AppleIdentityVerifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

import java.security.KeyFactory;
import java.security.interfaces.ECPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;

/**
 * 탈퇴 시점에 새 authorization code 를 교환해 refresh token 을 얻고 곧바로 폐기한다. 애플 토큰은 저장하지 않는다.
 * V1(seoulection-server #46·#47)에서 옮겨 왔다.
 *
 * <p>client secret 은 애플 규격대로 .p8 키(ES256)로 서명한 5분짜리 JWT 다(iss=팀 ID, sub=클라이언트 ID).
 */
@Component
public class AppleTokenRevoker implements AppleAccountRevoker {

    private final AppleIdentityVerifier verifier;
    private final String clientId;
    private final String teamId;
    private final String keyId;
    private final String privateKey;
    private final RestClient client;

    public AppleTokenRevoker(AppleIdentityVerifier verifier,
                             @Value("${apple.client-id:}") String clientId,
                             @Value("${apple.team-id:}") String teamId,
                             @Value("${apple.key-id:}") String keyId,
                             @Value("${apple.private-key:}") String privateKey) {
        this.verifier = verifier;
        this.clientId = clientId;
        this.teamId = teamId;
        this.keyId = keyId;
        this.privateKey = privateKey;
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(10_000);
        this.client = RestClient.builder().baseUrl("https://appleid.apple.com")
                .requestFactory(factory).build();
    }

    @Override
    public void revoke(String code, String expectedSubject) {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("Sign in with Apple again to delete this account.");
        }
        String secret = clientSecret();
        var form = new LinkedMultiValueMap<String, String>();
        form.add("client_id", clientId);
        form.add("client_secret", secret);
        form.add("grant_type", "authorization_code");
        form.add("code", code);
        var response = client.post().uri("/auth/token").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form).retrieve().body(TokenResponse.class);
        // 🔴 교환 결과가 이 계정의 애플 계정인지 확인한다 — 아니면 남의 애플 코드로 내 계정을 지우는 셈이다.
        if (response == null || response.id_token() == null || response.refresh_token() == null
                || response.refresh_token().isBlank()
                || !expectedSubject.equals(verifier.verify(response.id_token()).providerId())) {
            throw new UnauthenticatedException("Use the Apple account associated with this profile.");
        }
        form.clear();
        form.add("client_id", clientId);
        form.add("client_secret", secret);
        form.add("token", response.refresh_token());
        form.add("token_type_hint", "refresh_token");
        client.post().uri("/auth/revoke").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form).retrieve().toBodilessEntity();
    }

    private String clientSecret() {
        if (clientId.isBlank() || teamId.isBlank() || keyId.isBlank() || privateKey.isBlank()) {
            throw new IllegalStateException("Apple token revocation credentials are not configured.");
        }
        try {
            String pem = privateKey.replace("\\n", "\n")
                    .replace("-----BEGIN PRIVATE KEY-----", "")
                    .replace("-----END PRIVATE KEY-----", "").replaceAll("\\s", "");
            var key = (ECPrivateKey) KeyFactory.getInstance("EC")
                    .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(pem)));
            Instant now = Instant.now();
            var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.ES256).keyID(keyId).build(),
                    new JWTClaimsSet.Builder().issuer(teamId).subject(clientId)
                            .audience("https://appleid.apple.com").issueTime(Date.from(now))
                            .expirationTime(Date.from(now.plusSeconds(300))).build());
            jwt.sign(new ECDSASigner(key));
            return jwt.serialize();
        } catch (Exception e) {
            // ⚠️ cause 를 반드시 넘길 것(V1 #47). 버리면 .p8 이 왜 안 읽혔는지(따옴표 혼입·줄바꿈 유실·잘못된 키)를
            //    로그로 알 수 없다 — V1 운영에서 .env 에 변수명과 따옴표가 값으로 섞여 원인 파악에 한참 걸렸다.
            throw new IllegalStateException(
                    "Unable to create Apple client secret — check APPLE_PRIVATE_KEY/KEY_ID/TEAM_ID.", e);
        }
    }

    /** Jackson 이 역직렬화하므로 public 이어야 한다. 애플 응답 필드명 그대로다. */
    public record TokenResponse(String id_token, String refresh_token) {
    }
}
