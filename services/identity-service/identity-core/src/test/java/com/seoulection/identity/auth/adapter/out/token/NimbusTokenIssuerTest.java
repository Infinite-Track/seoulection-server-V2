package com.seoulection.identity.auth.adapter.out.token;

import com.seoulection.configuration.security.TokenGenerationStore;

import com.seoulection.configuration.security.AccessTokenBlacklist;
import com.seoulection.configuration.security.NimbusTokenVerifier;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.seoulection.configuration.security.UnauthenticatedException;
import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.configuration.security.AccessTokenBlacklist;
import com.seoulection.configuration.security.NimbusTokenVerifier;
import com.seoulection.configuration.security.TokenGenerationStore;
import com.seoulection.identity.auth.domain.model.TokenPair;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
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

    /** 취소 여부만 기억하는 인메모리 블랙리스트. 외부 의존이 없으니 모킹하지 않고 실제 구현을 쓴다. */
    private final InMemoryBlacklist blacklist = new InMemoryBlacklist();

    /** 사용자별 토큰 세대. 마찬가지로 모킹 대신 실제 구현. */
    private final InMemoryGenerationStore generationStore = new InMemoryGenerationStore();

    private final NimbusTokenIssuer issuer = newIssuer(SECRET, ACCESS_TTL, REFRESH_TTL);

    /**
     * 2026-09-01 부터 발급과 검증은 별개 클래스다(발급은 identity 만, 검증은 모든 서비스가 — research.md R3).
     * 이 테스트는 <b>둘을 짝지어</b> "발급한 토큰이 검증을 통과하는가"를 본다 — 그게 계약이다.
     */
    private final NimbusTokenVerifier verifier = new NimbusTokenVerifier(SECRET, blacklist, generationStore);

    private NimbusTokenIssuer newIssuer(String secret, Duration accessTtl, Duration refreshTtl) {
        return new NimbusTokenIssuer(secret, accessTtl, refreshTtl, generationStore);
    }

    static class InMemoryBlacklist implements AccessTokenBlacklist {
        private final Set<String> revoked = new HashSet<>();

        @Override
        public void revoke(String tokenId, Instant expiresAt) {
            revoked.add(tokenId);
        }

        @Override
        public boolean isRevoked(String tokenId) {
            return revoked.contains(tokenId);
        }
    }

    static class InMemoryGenerationStore implements TokenGenerationStore {
        private final Map<Long, Long> generations = new HashMap<>();

        @Override
        public long current(Long userId) {
            return generations.getOrDefault(userId, 0L);
        }

        @Override
        public long invalidateAll(Long userId) {
            return generations.merge(userId, 1L, Long::sum);
        }
    }

    @Test
    @DisplayName("발급한 액세스 토큰은 검증을 통과하고 사용자 PK와 토큰 식별자를 복원한다")
    void issuedAccessToken_verifies() {
        TokenPair tokens = issuer.issue(42L, 0L);

        AuthenticatedUser user = verifier.verify(tokens.accessToken().value());

        assertThat(user.userId()).isEqualTo(42L);
        // jti가 없으면 로그아웃 시 "이 토큰만" 블랙리스트에 올릴 수 없다(US4가 불가능해진다).
        assertThat(user.tokenId()).isNotBlank();
    }

    @Test
    @DisplayName("★ 옛 세대의 액세스 토큰은 거부된다 (비밀번호 변경 = 전 세션 종료)")
    void tokenOfOldGeneration_rejected() {
        String oldToken = issuer.issue(42L, generationStore.current(42L)).accessToken().value();
        assertThat(verifier.verify(oldToken).userId()).isEqualTo(42L); // 세대를 올리기 전엔 멀쩡하다

        // 비밀번호 변경이 하는 일. 만료(30분)를 기다릴 필요 없이 즉시 죽어야 한다 —
        // 안 그러면 털렸다고 생각해 비밀번호를 바꿨는데 공격자 세션이 30분 더 열려 있다.
        // ⚠️ 같은 밀리초 안에 벌어져도 죽어야 한다(정수 비교라 시간 granularity 창이 없다).
        long newGeneration = generationStore.invalidateAll(42L);

        assertThatThrownBy(() -> verifier.verify(oldToken))
                .as("세대가 오르면 그 이전 토큰은 서명이 유효해도 죽어야 한다")
                .isInstanceOf(UnauthenticatedException.class);

        // 새 세대로 발급한 토큰은 통한다(= 변경을 요청한 기기는 계속 쓸 수 있다).
        String newToken = issuer.issue(42L, newGeneration).accessToken().value();
        assertThat(verifier.verify(newToken).userId()).isEqualTo(42L);
    }

    @Test
    @DisplayName("세대는 사용자별이다 — 남의 비밀번호 변경에 내 토큰이 죽지 않는다")
    void invalidation_isPerUser() {
        String mine = issuer.issue(7L, generationStore.current(7L)).accessToken().value();

        generationStore.invalidateAll(42L); // 다른 사용자

        assertThat(verifier.verify(mine).userId()).isEqualTo(7L);
    }

    @Test
    @DisplayName("액세스 토큰 만료 시각은 TTL만큼 뒤다")
    void accessToken_expiresAfterTtl() {
        Instant before = Instant.now();

        TokenPair tokens = issuer.issue(1L, 0L);

        assertThat(tokens.accessToken().expiresAt())
                .isBetween(before.plus(ACCESS_TTL).minusSeconds(5), before.plus(ACCESS_TTL).plusSeconds(5));
    }

    @Test
    @DisplayName("리프레시 토큰은 JWT가 아니라 불투명 문자열이고, 매번 다르다")
    void refreshToken_isOpaqueAndUnique() {
        String first = issuer.issue(1L, 0L).refreshToken().value();
        String second = issuer.issue(1L, 0L).refreshToken().value();

        assertThat(first).isNotEqualTo(second);
        assertThat(first).doesNotContain("."); // JWT라면 header.payload.signature 구조라 점이 있다
    }

    @Test
    @DisplayName("서명이 다른(위조된) 토큰은 거부된다")
    void forgedToken_rejected() {
        NimbusTokenIssuer attacker = newIssuer(
                "attacker-secret-key-different-but-long-enough!", ACCESS_TTL, REFRESH_TTL);
        String forged = attacker.issue(1L, 0L).accessToken().value();

        assertThatThrownBy(() -> verifier.verify(forged))
                .isInstanceOf(UnauthenticatedException.class);
    }

    @Test
    @DisplayName("만료된 토큰은 거부된다")
    void expiredToken_rejected() {
        // 음수 TTL로는 만들 수 없다(JwtClaimsSet이 "expiresAt must be after issuedAt"으로 막는다).
        // 과거 시각으로 직접 서명한다. ⚠️ NimbusJwtDecoder는 기본 60초의 시계 오차를 허용하므로
        // 만료를 그보다 넉넉히(5분) 과거로 둔다 — 1분 전 만료로 테스트하면 통과해 버린다.
        String expired = signWithPastExpiry(SECRET, 1L, Duration.ofMinutes(5));

        assertThatThrownBy(() -> verifier.verify(expired))
                .isInstanceOf(UnauthenticatedException.class);
    }

    @Test
    @DisplayName("토큰 모양이 아닌 문자열은 거부된다")
    void garbageToken_rejected() {
        assertThatThrownBy(() -> verifier.verify("not-a-token"))
                .isInstanceOf(UnauthenticatedException.class);
    }

    @Test
    @DisplayName("취소된(로그아웃된) 토큰은 서명이 유효해도 거부된다 — 위조와 구별되지 않는다")
    void revokedToken_rejected() {
        TokenPair tokens = issuer.issue(1L, 0L);
        AuthenticatedUser user = verifier.verify(tokens.accessToken().value()); // 아직 유효

        blacklist.revoke(user.tokenId(), user.expiresAt());

        assertThatThrownBy(() -> verifier.verify(tokens.accessToken().value()))
                .isInstanceOf(UnauthenticatedException.class)
                .hasMessage("Please log in."); // 위조·만료와 동일한 메시지
    }

    @Test
    @DisplayName("시크릿이 32바이트 미만이면 생성 자체가 실패한다 (서명이 무력한 채로 기동 금지)")
    void shortSecret_failsFast() {
        // Nimbus 자체는 짧은 키를 거부하지 않는다 → NimbusTokenIssuer가 직접 막는다(FR-019).
        assertThatThrownBy(() -> newIssuer("too-short", ACCESS_TTL, REFRESH_TTL))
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
