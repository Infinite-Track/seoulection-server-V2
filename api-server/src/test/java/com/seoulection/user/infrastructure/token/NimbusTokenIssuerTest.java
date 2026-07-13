package com.seoulection.user.infrastructure.token;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.seoulection.common.UnauthenticatedException;
import com.seoulection.common.security.AuthenticatedUser;
import com.seoulection.user.domain.vo.TokenPair;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 토큰 발급·검증 어댑터 단위 테스트. Spring 컨텍스트 없이 직접 생성한다.
 */
class NimbusTokenIssuerTest {

    private static final String SECRET = "test-only-secret-key-not-for-production-32b+";
    private static final Duration ACCESS_TTL = Duration.ofMinutes(30);
    private static final Duration REFRESH_TTL = Duration.ofDays(14);

    private final NimbusTokenIssuer issuer = new NimbusTokenIssuer(SECRET, ACCESS_TTL, REFRESH_TTL);

    @Test
    @DisplayName("발급한 액세스 토큰은 검증을 통과하고 사용자 PK와 토큰 식별자를 복원한다")
    void issuedAccessToken_verifies() {
        TokenPair tokens = issuer.issue(42L);

        AuthenticatedUser user = issuer.verify(tokens.accessToken().value());

        assertThat(user.userId()).isEqualTo(42L);
        // jti가 없으면 로그아웃 시 "이 토큰만" 블랙리스트에 올릴 수 없다(US4가 불가능해진다).
        assertThat(user.tokenId()).isNotBlank();
    }

    @Test
    @DisplayName("액세스 토큰 만료 시각은 TTL만큼 뒤다")
    void accessToken_expiresAfterTtl() {
        Instant before = Instant.now();

        TokenPair tokens = issuer.issue(1L);

        assertThat(tokens.accessToken().expiresAt())
                .isBetween(before.plus(ACCESS_TTL).minusSeconds(5), before.plus(ACCESS_TTL).plusSeconds(5));
    }

    @Test
    @DisplayName("리프레시 토큰은 JWT가 아니라 불투명 문자열이고, 매번 다르다")
    void refreshToken_isOpaqueAndUnique() {
        String first = issuer.issue(1L).refreshToken().value();
        String second = issuer.issue(1L).refreshToken().value();

        assertThat(first).isNotEqualTo(second);
        assertThat(first).doesNotContain("."); // JWT라면 header.payload.signature 구조라 점이 있다
    }

    @Test
    @DisplayName("서명이 다른(위조된) 토큰은 거부된다")
    void forgedToken_rejected() {
        NimbusTokenIssuer attacker = new NimbusTokenIssuer(
                "attacker-secret-key-different-but-long-enough!", ACCESS_TTL, REFRESH_TTL);
        String forged = attacker.issue(1L).accessToken().value();

        assertThatThrownBy(() -> issuer.verify(forged))
                .isInstanceOf(UnauthenticatedException.class);
    }

    @Test
    @DisplayName("만료된 토큰은 거부된다")
    void expiredToken_rejected() {
        // 음수 TTL로는 만들 수 없다(JwtClaimsSet이 "expiresAt must be after issuedAt"으로 막는다).
        // 과거 시각으로 직접 서명한다. ⚠️ NimbusJwtDecoder는 기본 60초의 시계 오차를 허용하므로
        // 만료를 그보다 넉넉히(5분) 과거로 둔다 — 1분 전 만료로 테스트하면 통과해 버린다.
        String expired = signWithPastExpiry(SECRET, 1L, Duration.ofMinutes(5));

        assertThatThrownBy(() -> issuer.verify(expired))
                .isInstanceOf(UnauthenticatedException.class);
    }

    @Test
    @DisplayName("토큰 모양이 아닌 문자열은 거부된다")
    void garbageToken_rejected() {
        assertThatThrownBy(() -> issuer.verify("not-a-token"))
                .isInstanceOf(UnauthenticatedException.class);
    }

    @Test
    @DisplayName("시크릿이 32바이트 미만이면 생성 자체가 실패한다 (서명이 무력한 채로 기동 금지)")
    void shortSecret_failsFast() {
        // Nimbus 자체는 짧은 키를 거부하지 않는다 → NimbusTokenIssuer가 직접 막는다(FR-019).
        assertThatThrownBy(() -> new NimbusTokenIssuer("too-short", ACCESS_TTL, REFRESH_TTL))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32바이트");
    }

    /** 이미 만료된 액세스 토큰을 만든다(정상 발급 경로로는 만들 수 없으므로 직접 서명). */
    private static String signWithPastExpiry(String secret, long userId, Duration expiredAgo) {
        SecretKey key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));

        Instant expiry = Instant.now().minus(expiredAgo);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(String.valueOf(userId))
                .claim("jti", UUID.randomUUID().toString())
                .issuedAt(expiry.minus(ACCESS_TTL))
                .expiresAt(expiry)
                .build();

        return encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }
}
