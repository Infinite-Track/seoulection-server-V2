package com.seoulection.gateway;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * identity 가 발급하는 것과 <b>같은 형태</b>의 액세스 토큰 — {@code sub}·{@code jti}·{@code gen}·{@code iat}·{@code exp}.
 *
 * <p>🔴 <b>형태를 줄이지 말 것.</b> 게이트웨이는 이제 {@code NimbusTokenVerifier} 로 전체 검증을 하므로
 * {@code jti} 나 {@code gen} 이 빠진 토큰은 서명이 맞아도 거부된다. 그러면 "서명이 틀려서 401"을 보려던 테스트가
 * 실제로는 "jti 가 없어서 401"로 통과해 <b>아무것도 지키지 못한다.</b> 한 가지만 틀린 토큰을 만들어야 한다.
 *
 * <p>{@code gen} 은 0 이다 — Redis 에 세대 키가 없으면 현재 세대가 0 이다({@code RedisTokenGenerationStore}).
 * 세대 무효화를 시험하려면 Redis 의 {@code user:{id}:tokenGen} 을 올린다.
 */
final class TestTokens {

    static final long USER_ID = 1L;
    private static final long CURRENT_GENERATION = 0L;

    private TestTokens() {
    }

    /** 10분 뒤 만료되는, 모든 검사를 통과하는 토큰. */
    static String valid(String secret) {
        return valid(secret, UUID.randomUUID().toString());
    }

    /** {@code jti} 를 지정한 유효 토큰 — 블랙리스트에 올려 취소를 시험할 때 쓴다. */
    static String valid(String secret, String jti) {
        return sign(secret, jti, Instant.now().plus(10, ChronoUnit.MINUTES));
    }

    /** {@code exp} 만 다르고 나머지는 유효한 토큰. ⚠️ 만료 시험은 5분 이상 과거로 — 디코더가 60초를 봐준다(#14b). */
    static String expiringAt(String secret, Instant expiresAt) {
        return sign(secret, UUID.randomUUID().toString(), expiresAt);
    }

    private static String sign(String secret, String jti, Instant expiresAt) {
        var claims = new JWTClaimsSet.Builder()
                .subject(String.valueOf(USER_ID))
                .jwtID(jti)
                .claim("gen", CURRENT_GENERATION)
                .issueTime(Date.from(expiresAt.minus(30, ChronoUnit.MINUTES)))
                .expirationTime(Date.from(expiresAt))
                .build();
        try {
            var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(new MACSigner(secret.getBytes(UTF_8)));
            return jwt.serialize();
        } catch (Exception e) {
            throw new IllegalStateException("테스트 토큰 서명 실패", e);
        }
    }
}
