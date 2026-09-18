package com.seoulection.configuration.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

/**
 * 액세스 토큰 검증의 <b>유일한 구현</b>. 모든 서비스가 이걸 그대로 쓴다.
 *
 * <p><b>왜 common 에 있나:</b> 토큰을 검증하는 곳이 둘이다 — <b>게이트웨이</b>(header 모드 서비스 앞의 유일한 관문,
 * research.md R3·T038o)와 <b>identity</b>(토큰 발급자). 둘이 따로 구현하면 취소·세대 검사가 한쪽에서만 빠져
 * 로그아웃이 부분적으로만 동작한다. 그래서 구현은 여기 하나다(2026-09-14 게이트웨이 전용 검증기 제거).
 *
 * <p><b>발급({@code TokenIssuer})과 분리한 이유:</b> 검증은 모든 서비스가 하지만
 * <b>발급은 identity 만</b> 한다. 한 클래스에 두면 발급 능력이 모든 서비스에 딸려간다 —
 * 비대칭 서명으로 넘어갈 때 "identity 만 개인키를 갖는다"가 성립하지 않는다.
 *
 * <p>세 가지를 검사한다: <b>서명 진위 · 만료 · 취소</b>. 무엇이 실패하든 <b>같은 예외</b>를 던진다 —
 * 사유를 구분해 알려주면 공격자에게 "서명은 맞는데 로그아웃됐다" 같은 정보를 준다.
 */
// 🔴 토큰 모드에서만 만든다. 헤더 모드 서비스(skin·product·알림)는 JWT 라이브러리를 클래스패스에
//    두지 않으므로, 조건 없이 @Component 면 스캔 도중 NoClassDefFoundError 로 **기동이 죽는다**
//    (2026-09-02 실측: 알림 서비스에서 "org/springframework/security/oauth2/jwt/JwtDecoder").
@ConditionalOnProperty(name = "app.auth.mode", havingValue = "token", matchIfMissing = true)
@Component
public class NimbusTokenVerifier implements TokenVerifier {

    private static final Logger log = LoggerFactory.getLogger(NimbusTokenVerifier.class);

    /** 블랙리스트로 개별 토큰을 지목하기 위한 클레임. 이게 없으면 "이 토큰만" 죽일 수 없다. */
    private static final String CLAIM_TOKEN_ID = "jti";

    /** 이 토큰이 속한 세대. 현재 세대와 다르면 죽은 토큰이다. */
    private static final String CLAIM_GENERATION = "gen";

    /** HS256 서명에 필요한 최소 키 길이(256비트 = 32바이트). */
    private static final int MIN_SECRET_BYTES = 32;

    private final JwtDecoder decoder;
    private final AccessTokenBlacklist blacklist;
    private final TokenGenerationStore generationStore;

    public NimbusTokenVerifier(
            @Value("${jwt.secret}") String secret,
            AccessTokenBlacklist blacklist,
            TokenGenerationStore generationStore) {
        this.blacklist = blacklist;
        this.generationStore = generationStore;

        // ⚠️ Nimbus 는 짧은 키를 생성 시점에 거부하지 않는다(실측 확인 — 조용히 만들어진다).
        //    짧은 키로 기동하면 "잘 도는 것처럼" 보이므로 기동 자체를 실패시킨다.
        byte[] secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "jwt.secret이 너무 짧습니다. HS256은 최소 %d바이트가 필요한데 %d바이트입니다. (예: openssl rand -base64 48)"
                            .formatted(MIN_SECRET_BYTES, secretBytes.length));
        }
        SecretKey key = new SecretKeySpec(secretBytes, "HmacSHA256");
        this.decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    }

    @Override
    public AuthenticatedUser verify(String token) {
        Jwt jwt;
        try {
            jwt = decoder.decode(token); // 서명 불일치·만료·형식 오류 모두 JwtException
        } catch (JwtException e) {
            log.info("액세스 토큰 검증 실패: {}", e.getMessage());
            throw new UnauthenticatedException("Please log in.");
        }

        String tokenId = jwt.getClaimAsString(CLAIM_TOKEN_ID);
        // jti 없는 토큰은 취소 대상으로 지목할 수 없다 → 블랙리스트를 우회하는 토큰이 된다.
        if (tokenId == null || tokenId.isBlank()) {
            log.info("jti 없는 액세스 토큰 — 우리가 발급한 토큰이 아니다");
            throw new UnauthenticatedException("Please log in.");
        }

        // 서명이 유효해도 로그아웃된 토큰이면 죽은 것이다. 이 조회 1회가 "즉시 강제 로그아웃"의 대가다.
        if (blacklist.isRevoked(tokenId)) {
            log.info("취소된 액세스 토큰 사용 시도: jti={}", tokenId);
            throw new UnauthenticatedException("Please log in.");
        }

        Long userId;
        try {
            userId = Long.valueOf(jwt.getSubject());
        } catch (NumberFormatException e) {
            log.info("액세스 토큰의 subject가 사용자 PK가 아님: {}", jwt.getSubject());
            throw new UnauthenticatedException("Please log in.");
        }

        // 개별 취소(블랙리스트)와 달리, 이건 "이 사용자의 옛 세대 토큰 전부"를 한 번에 죽인다.
        // ⚠️ 시각(iat) 비교로 짜지 말 것 — iat는 초 단위라 같은 초에 발급된 토큰이 살아남는다.
        //    정수 비교인 세대에는 그 창이 없다(likely-mistakes #14d).
        // JSON 정수가 Integer로 올지 Long으로 올지는 파서에 달렸다 — 구체 타입에 기대지 않는다.
        Long generation = jwt.getClaim(CLAIM_GENERATION) instanceof Number n ? n.longValue() : null;
        // 세대 클레임이 없는 토큰은 현재 세대와 비교할 수 없다 → 거부한다(무효화를 우회하는 구멍이 된다).
        if (generation == null || generation != generationStore.current(userId)) {
            log.info("옛 세대(또는 세대 없는) 액세스 토큰 사용 시도: userId={}, tokenGen={}", userId, generation);
            throw new UnauthenticatedException("Please log in.");
        }

        return new AuthenticatedUser(userId, tokenId, jwt.getExpiresAt());
    }
}
