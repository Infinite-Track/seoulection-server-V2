package com.seoulection.identity.auth.adapter.out.token;

import com.seoulection.configuration.security.TokenGenerationStore;


import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.seoulection.configuration.security.UnauthenticatedException;
import com.seoulection.configuration.security.AccessTokenBlacklist;
import com.seoulection.identity.auth.application.port.out.TokenIssuer;
import com.seoulection.configuration.security.TokenGenerationStore;
import com.seoulection.identity.auth.domain.model.IssuedToken;
import com.seoulection.identity.auth.domain.model.TokenPair;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

/**
 * JWT 발급·검증 어댑터 — {@link TokenIssuer}(발급)와 {@link TokenVerifier}(검증)를 함께 구현한다.
 *
 * <p><b>왜 jjwt가 아니라 Nimbus인가:</b> {@code io.jsonwebtoken:jjwt-jackson}은 Jackson 2를 전이 의존으로
 * 끌고 온다. 이 프로젝트는 Jackson 3({@code tools.jackson.*})이라, 넣는 순간 클래스패스에 둘이 공존하고
 * 없어야 할 {@code com.fasterxml.jackson.databind.ObjectMapper}가 잡히기 시작한다.
 * Spring Security가 이미 Nimbus 기반 {@link JwtEncoder}/{@link JwtDecoder}를 제공하므로 그걸 쓴다.
 * (근거: specs/002-jwt-auth/research.md R1)
 */
/*
 * ⚠️ 2026-09-01: 검증 책임을 platform/security 의 NimbusTokenVerifier 로 분리했다.
 *    이유는 "발급은 identity 만, 검증은 모든 서비스가" 이기 때문이다 — 한 클래스에 두면
 *    발급 능력이 모든 서비스에 딸려가고, 비대칭 서명으로 넘어갈 때
 *    "identity 만 개인키를 갖는다"가 성립하지 않는다(research.md R3).
 */
@Component
public class NimbusTokenIssuer implements TokenIssuer {


    /** 블랙리스트로 개별 토큰을 지목하기 위한 클레임. 이게 없으면 "이 토큰만" 죽일 수 없다. */
    private static final String CLAIM_TOKEN_ID = "jti";

    /** 이 토큰이 속한 세대. 현재 세대와 다르면 죽은 토큰이다({@link TokenGenerationStore}). */
    private static final String CLAIM_GENERATION = "gen";

    /** HS256 서명에 필요한 최소 키 길이(256비트 = 32바이트). 미달이면 서명 강도가 알고리즘 요구에 못 미친다. */
    private static final int MIN_SECRET_BYTES = 32;

    private final JwtEncoder encoder;
    private final Duration accessTokenTtl;
    private final Duration refreshTokenTtl;
    private final TokenGenerationStore generationStore;
    private final SecureRandom random = new SecureRandom();

    public NimbusTokenIssuer(
            @Value("${jwt.secret}") String secret,
            @Value("${jwt.access-token-ttl}") Duration accessTokenTtl,
            @Value("${jwt.refresh-token-ttl}") Duration refreshTokenTtl,
            TokenGenerationStore generationStore) {
        this.generationStore = generationStore;
        // ⚠️ Nimbus는 짧은 키를 생성 시점에 거부하지 않는다(테스트로 확인함 — 조용히 만들어진다).
        // 따라서 길이 검증을 여기서 직접 한다. 짧은 키로 기동하면 서명 강도가 HS256 요구에 못 미친 채
        // "잘 도는 것처럼" 보이므로, 기동 자체를 실패시킨다(FR-019).
        byte[] secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "jwt.secret이 너무 짧습니다. HS256은 최소 %d바이트가 필요한데 %d바이트입니다. (예: openssl rand -base64 48)"
                            .formatted(MIN_SECRET_BYTES, secretBytes.length));
        }

        SecretKey key = new SecretKeySpec(secretBytes, "HmacSHA256");
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        this.accessTokenTtl = accessTokenTtl;
        this.refreshTokenTtl = refreshTokenTtl;
    }

    @Override
    public TokenPair issue(Long userId, long generation) {
        return new TokenPair(issueAccessToken(userId, generation), issueRefreshToken());
    }

    private IssuedToken issueAccessToken(Long userId, long generation) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(accessTokenTtl);

        // 이메일·닉네임은 담지 않는다. JWT는 서명됐을 뿐 암호화되지 않아 누구나 내용을 디코드할 수 있다.
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(String.valueOf(userId))
                .claim(CLAIM_TOKEN_ID, UUID.randomUUID().toString())
                .claim(CLAIM_GENERATION, generation)
                .issuedAt(now)
                .expiresAt(expiresAt)
                .build();

        String value = encoder.encode(
                JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new IssuedToken(value, expiresAt);
    }

    /**
     * 리프레시 토큰은 <b>JWT가 아니라 불투명(opaque) 랜덤 문자열</b>이다.
     *
     * <p>어차피 저장소 조회로 유효성을 판정하므로(저장소에 없으면 거부) 서명 검증을 덧붙여봐야
     * 같은 판정을 두 번 하는 것이고, "서명은 유효한데 저장소엔 없는" 상태를 다루는 코드만 늘어난다.
     */
    private IssuedToken issueRefreshToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String value = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        return new IssuedToken(value, Instant.now().plus(refreshTokenTtl));
    }

}
