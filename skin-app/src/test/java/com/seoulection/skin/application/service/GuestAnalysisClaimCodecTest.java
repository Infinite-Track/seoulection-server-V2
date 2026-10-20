package com.seoulection.skin.application.service;

import com.seoulection.skin.domain.vo.CategoryScore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GuestAnalysisClaimCodecTest {

    private static final String SECRET = "test-secret-that-is-at-least-32-bytes-long!!";
    private final GuestAnalysisClaimCodec codec = new GuestAnalysisClaimCodec(SECRET, Duration.ofHours(2));
    private static final Instant AT = Instant.parse("2026-10-21T01:00:00Z");

    @Test
    @DisplayName("★ 발급한 티켓을 그대로 되읽는다 — 분석 id·공급자·모델 버전·지표·시각")
    void roundTrip() {
        String token = codec.issue("a-1", "model", "skin v2", null,
                List.of(new CategoryScore("pores_score", 0.4)), AT);

        var claim = codec.verify(token);

        assertThat(claim.analysisId()).isEqualTo("a-1");
        assertThat(claim.provider()).isEqualTo("model");
        assertThat(claim.modelVersion()).isEqualTo("skin v2");
        assertThat(claim.skinTypeCode()).isNull();
        assertThat(claim.categories()).containsExactly(new CategoryScore("pores_score", 0.4));
        assertThat(claim.analyzedAt()).isEqualTo(AT);
    }

    @Test
    @DisplayName("다른 키로 서명했거나 고친 티켓은 400")
    void rejectsForeignOrTamperedTokens() {
        var other = new GuestAnalysisClaimCodec("another-secret-that-is-at-least-32-bytes!!", Duration.ofHours(2));
        String foreign = other.issue("a-1", "model", null, null, List.of(new CategoryScore("pores_score", 0.4)), AT);
        String token = codec.issue("a-1", "model", null, null, List.of(new CategoryScore("pores_score", 0.4)), AT);

        assertThatThrownBy(() -> codec.verify(foreign)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> codec.verify(token + "x")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("만료된 티켓은 400")
    void rejectsExpired() {
        var key = new javax.crypto.spec.SecretKeySpec(SECRET.getBytes(java.nio.charset.StandardCharsets.UTF_8), "HmacSHA256");
        var encoder = new org.springframework.security.oauth2.jwt.NimbusJwtEncoder(
                new com.nimbusds.jose.jwk.source.ImmutableSecret<>(key));
        Instant past = Instant.now().minus(Duration.ofHours(3));
        var claims = org.springframework.security.oauth2.jwt.JwtClaimsSet.builder()
                .subject(GuestAnalysisClaimCodec.SUBJECT).id("a-1").issuedAt(past).expiresAt(past.plus(Duration.ofHours(2)))
                .claim("provider", "model")
                .claim("categories", List.of(java.util.Map.of("key", "pores_score", "score", 0.4)))
                .claim("analyzedAt", AT.toString()).build();
        String token = encoder.encode(org.springframework.security.oauth2.jwt.JwtEncoderParameters.from(
                org.springframework.security.oauth2.jwt.JwsHeader.with(
                        org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256).build(), claims)).getTokenValue();

        assertThatThrownBy(() -> codec.verify(token)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("서명 키가 32바이트보다 짧으면 기동 실패")
    void shortSecretFailsFast() {
        assertThatThrownBy(() -> new GuestAnalysisClaimCodec("short", Duration.ofHours(2)))
                .isInstanceOf(IllegalStateException.class);
    }
}
