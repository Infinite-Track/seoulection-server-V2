package com.seoulection.identity.auth.adapter.out.token;

import com.seoulection.configuration.security.UnauthenticatedException;
import com.seoulection.identity.auth.application.port.out.SocialIdTokenVerifier.SocialAccount;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 애플 ID 토큰의 클레임 검증. 서명은 애플만 만들 수 있으므로 디코더를 갈아 끼우고 <b>디코드 이후의 판정</b>을 본다.
 */
class AppleIdTokenVerifierTest {

    private static final String CLIENT_ID = "com.example.app";

    @Test
    @DisplayName("애플 발급·우리 aud·만료 전이면 sub 를 안정 식별자로 돌려준다(email_verified 문자열 \"true\" 도 받는다)")
    void acceptsValidToken() {
        SocialAccount account = verifierReturning(
                token("https://appleid.apple.com", CLIENT_ID, Instant.now().plusSeconds(60), "true")).verify("t");

        assertThat(account.provider()).isEqualTo("apple");
        assertThat(account.providerId()).isEqualTo("stable-apple-subject");
        assertThat(account.email()).isEqualTo("relay@privaterelay.appleid.com");
        assertThat(account.emailVerified()).isTrue();
    }

    @Test
    @DisplayName("🔴 다른 앱의 aud·애플이 아닌 iss·만료된 토큰은 거부한다 — 서명이 진짜여도")
    void rejectsWrongAudienceIssuerAndExpiry() {
        for (Jwt jwt : List.of(
                token("https://appleid.apple.com", "other.app", Instant.now().plusSeconds(60), true),
                token("https://attacker.example", CLIENT_ID, Instant.now().plusSeconds(60), true),
                token("https://appleid.apple.com", CLIENT_ID, Instant.now().minusSeconds(1), true))) {
            assertThatThrownBy(() -> verifierReturning(jwt).verify("t"))
                    .isInstanceOf(UnauthenticatedException.class);
        }
    }

    @Test
    @DisplayName("서명 검증 실패는 401, client-id 미설정은 사용 시점에 설정 오류")
    void rejectsBadSignatureAndMissingConfiguration() {
        AppleIdTokenVerifier badSignature = new AppleIdTokenVerifier(CLIENT_ID, ignored -> {
            throw new BadJwtException("invalid signature");
        });
        assertThatThrownBy(() -> badSignature.verify("t")).isInstanceOf(UnauthenticatedException.class);

        assertThatThrownBy(() -> new AppleIdTokenVerifier("", ignored -> null).verify("t"))
                .isInstanceOf(IllegalStateException.class);
    }

    private AppleIdTokenVerifier verifierReturning(Jwt jwt) {
        return new AppleIdTokenVerifier(CLIENT_ID, ignored -> jwt);
    }

    private Jwt token(String issuer, String audience, Instant expiresAt, Object emailVerified) {
        return Jwt.withTokenValue("t").header("alg", "RS256")
                .issuer(issuer).audience(List.of(audience)).subject("stable-apple-subject")
                .issuedAt(Instant.now().minusSeconds(120)).expiresAt(expiresAt)
                .claim("email", "relay@privaterelay.appleid.com")
                .claim("email_verified", emailVerified)
                .build();
    }
}
