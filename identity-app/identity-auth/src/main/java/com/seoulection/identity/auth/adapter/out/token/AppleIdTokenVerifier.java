package com.seoulection.identity.auth.adapter.out.token;

import com.seoulection.configuration.security.UnauthenticatedException;
import com.seoulection.identity.auth.application.port.out.AppleIdentityVerifier;
import com.seoulection.identity.auth.application.port.out.SocialIdTokenVerifier.SocialAccount;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * 애플 ID 토큰 검증 어댑터 — 애플 JWKS 로 서명을 검증하고 {@code iss}·{@code aud}·{@code sub}·{@code exp} 를 확인한다.
 * V1(seoulection-server #46)에서 옮겨 왔다.
 *
 * <p>{@code apple.client-id} 는 iOS 앱의 <b>번들 ID</b> 다(네이티브 Sign in with Apple 의 aud).
 * 🔴 {@code aud} 검증이 핵심이다 — 없으면 아무 애플 앱에서 받은 토큰으로 로그인된다(서명은 진짜 애플 것이다).
 */
@Component
public class AppleIdTokenVerifier implements AppleIdentityVerifier {

    private static final Logger log = LoggerFactory.getLogger(AppleIdTokenVerifier.class);

    private static final String PROVIDER = "apple";
    private static final String ISSUER = "https://appleid.apple.com";
    private static final String JWK_SET_URI = "https://appleid.apple.com/auth/keys";

    private final JwtDecoder decoder;
    private final String clientId;

    @Autowired
    public AppleIdTokenVerifier(@Value("${apple.client-id:}") String clientId) {
        this(clientId, NimbusJwtDecoder.withJwkSetUri(JWK_SET_URI).build());
    }

    /** 테스트가 디코더를 갈아 끼운다(애플 서명 토큰을 만들 수 없으므로). */
    AppleIdTokenVerifier(String clientId, JwtDecoder decoder) {
        this.clientId = clientId;
        this.decoder = decoder;
    }

    @Override
    public SocialAccount verify(String idToken) {
        // 구글과 같은 이유로 기동 시점이 아니라 사용 시점에 막는다 — 이 값이 없어도 나머지 기능은 정상이어야 한다.
        if (clientId == null || clientId.isBlank()) {
            throw new IllegalStateException("apple.client-id가 설정되지 않았습니다. APPLE_CLIENT_ID를 주입하세요.");
        }
        Jwt jwt;
        try {
            jwt = decoder.decode(idToken);
        } catch (JwtException | IllegalArgumentException e) {
            log.info("애플 ID 토큰 검증 실패: {}", e.getMessage());
            throw new UnauthenticatedException("Please sign in with Apple again.");
        }
        if (!ISSUER.equals(jwt.getClaimAsString("iss"))
                || jwt.getAudience() == null || !jwt.getAudience().contains(clientId)
                || jwt.getSubject() == null || jwt.getSubject().isBlank()
                || jwt.getExpiresAt() == null || !jwt.getExpiresAt().isAfter(Instant.now())) {
            log.warn("애플 ID 토큰 클레임 불일치: iss={}, aud={}", jwt.getClaimAsString("iss"), jwt.getAudience());
            throw new UnauthenticatedException("Please sign in with Apple again.");
        }
        // ⚠️ email_verified 는 애플이 문자열("true")로도, 불리언으로도 준다 — 둘 다 받는다.
        boolean emailVerified = "true".equalsIgnoreCase(String.valueOf(jwt.getClaims().get("email_verified")));
        // 애플은 이름을 ID 토큰에 싣지 않는다(최초 동의 시 클라이언트에만 준다).
        return new SocialAccount(PROVIDER, jwt.getSubject(), jwt.getClaimAsString("email"), emailVerified, null);
    }
}
