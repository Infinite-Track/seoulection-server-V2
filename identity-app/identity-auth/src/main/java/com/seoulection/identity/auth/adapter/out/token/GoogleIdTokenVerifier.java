package com.seoulection.identity.auth.adapter.out.token;

import com.seoulection.configuration.security.UnauthenticatedException;
import com.seoulection.identity.auth.application.port.out.SocialIdTokenVerifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * 구글 ID 토큰 검증 어댑터. 구글의 <b>JWKS 공개키</b>로 서명을 검증하고 클레임을 확인한다.
 *
 * <p>새 의존성이 없다 — 자체 토큰 발급에 쓰는 것과 같은 Nimbus({@code spring-security-oauth2-jose})다.
 * {@code NimbusJwtDecoder}가 JWKS를 받아 캐시하고 키 회전도 알아서 따라간다.
 */
@Component
public class GoogleIdTokenVerifier implements SocialIdTokenVerifier {

    private static final Logger log = LoggerFactory.getLogger(GoogleIdTokenVerifier.class);

    private static final String PROVIDER = "google";
    private static final String JWK_SET_URI = "https://www.googleapis.com/oauth2/v3/certs";

    /**
     * 구글은 발급자를 <b>두 형태로</b> 쓴다(과거 호환). 하나만 받으면 멀쩡한 토큰이 거부된다.
     */
    private static final Set<String> VALID_ISSUERS =
            Set.of("https://accounts.google.com", "accounts.google.com");

    private final JwtDecoder decoder;
    private final String clientId;

    public GoogleIdTokenVerifier(@Value("${google.client-id:}") String clientId) {
        this.clientId = clientId;
        // 서명 검증만 디코더에 맡기고, 발급자·수신자는 아래에서 직접 본다 —
        // clientId가 비어 있을 수 있어(로컬·테스트) 디코더 생성 시점에 audience 검증기를 못 건다.
        this.decoder = NimbusJwtDecoder.withJwkSetUri(JWK_SET_URI).build();
    }

    @Override
    public SocialAccount verify(String idToken) {
        // 🔴 설정 누락을 조용히 넘기면 aud 검증이 사라져 <b>다른 앱의 구글 토큰으로도 로그인</b>이 된다.
        //    기동 시점이 아니라 사용 시점에 막는 이유: 이 값이 없어도 나머지 기능은 정상이어야 한다(테스트 포함).
        if (clientId == null || clientId.isBlank()) {
            throw new IllegalStateException(
                    "google.client-id가 설정되지 않았습니다. GOOGLE_CLIENT_ID를 주입하세요.");
        }

        Jwt jwt;
        try {
            jwt = decoder.decode(idToken);   // 서명·만료 검증
        } catch (JwtException e) {
            // 사유(서명 불일치·만료·형식 오류)를 밖으로 구분해 알리지 않는다. 구분은 로그로만.
            log.info("구글 ID 토큰 검증 실패: {}", e.getMessage());
            throw new UnauthenticatedException("Please log in.");
        }

        requireIssuer(jwt);
        requireAudience(jwt);

        String subject = jwt.getSubject();
        String email = jwt.getClaimAsString("email");
        if (subject == null || email == null || email.isBlank()) {
            // 구글은 openid 스코프면 sub를, email 스코프면 email을 준다. 없으면 우리가 쓸 수 없는 토큰이다.
            log.info("구글 ID 토큰에 sub 또는 email이 없다: sub={}", subject);
            throw new UnauthenticatedException("Please log in.");
        }

        return new SocialAccount(
                PROVIDER,
                subject,
                email,
                Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified")),
                jwt.getClaimAsString("name"));
    }

    private void requireIssuer(Jwt jwt) {
        String issuer = jwt.getClaimAsString("iss");
        if (!VALID_ISSUERS.contains(issuer)) {
            log.warn("구글이 아닌 발급자의 ID 토큰: iss={}", issuer);
            throw new UnauthenticatedException("Please log in.");
        }
    }

    /**
     * 🔴 <b>{@code aud} 검증이 이 클래스의 핵심이다.</b> 없으면 <b>아무 구글 앱에서나 받은 토큰</b>으로
     * 우리 서비스에 로그인할 수 있다 — 서명은 진짜 구글 것이라 서명 검증만으로는 절대 걸리지 않는다.
     */
    private void requireAudience(Jwt jwt) {
        List<String> audience = jwt.getAudience();
        if (audience == null || !audience.contains(clientId)) {
            log.warn("우리 클라이언트를 수신자로 하지 않는 ID 토큰: aud={}", audience);
            throw new UnauthenticatedException("Please log in.");
        }
    }
}
