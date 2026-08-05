package com.seoulection.user.infrastructure.token;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.seoulection.common.UnauthenticatedException;
import com.seoulection.common.security.AuthenticatedUser;
import com.seoulection.common.security.TokenVerifier;
import com.seoulection.common.security.UserRole;
import com.seoulection.user.application.AccessTokenBlacklist;
import com.seoulection.user.application.TokenIssuer;
import com.seoulection.user.application.TokenGenerationStore;
import com.seoulection.user.domain.vo.IssuedToken;
import com.seoulection.user.domain.vo.TokenPair;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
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
@Component
public class NimbusTokenIssuer implements TokenIssuer, TokenVerifier {

    private static final Logger log = LoggerFactory.getLogger(NimbusTokenIssuer.class);

    /** 블랙리스트로 개별 토큰을 지목하기 위한 클레임. 이게 없으면 "이 토큰만" 죽일 수 없다. */
    private static final String CLAIM_TOKEN_ID = "jti";

    /** 이 토큰이 속한 세대. 현재 세대와 다르면 죽은 토큰이다({@link TokenGenerationStore}). */
    private static final String CLAIM_GENERATION = "gen";

    /**
     * 권한 등급({@link UserRole}). 경로별 인가가 이 값 하나에 달려 있다.
     *
     * <p>⚠️ <b>클레임이 없으면 {@link UserRole#USER}로 본다.</b> 이 기능 배포 시점에 이미 발급돼 살아 있는
     * 토큰들에는 이 클레임이 없기 때문이다 — 거부하면 멀쩡한 사용자가 전부 튕겨나간다. 게스트 토큰은
     * <b>이 코드가 생긴 뒤에만</b> 발급되므로 "클레임 없음 → USER" 관대함이 권한 상승 구멍이 되지는 않는다.
     */
    private static final String CLAIM_ROLE = "role";

    /** HS256 서명에 필요한 최소 키 길이(256비트 = 32바이트). 미달이면 서명 강도가 알고리즘 요구에 못 미친다. */
    private static final int MIN_SECRET_BYTES = 32;

    private final JwtEncoder encoder;
    private final JwtDecoder decoder;
    private final Duration accessTokenTtl;
    private final Duration refreshTokenTtl;
    private final AccessTokenBlacklist blacklist;
    private final TokenGenerationStore generationStore;
    private final SecureRandom random = new SecureRandom();

    public NimbusTokenIssuer(
            @Value("${jwt.secret}") String secret,
            @Value("${jwt.access-token-ttl}") Duration accessTokenTtl,
            @Value("${jwt.refresh-token-ttl}") Duration refreshTokenTtl,
            AccessTokenBlacklist blacklist,
            TokenGenerationStore generationStore) {
        this.blacklist = blacklist;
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
        this.decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        this.accessTokenTtl = accessTokenTtl;
        this.refreshTokenTtl = refreshTokenTtl;
    }

    @Override
    public TokenPair issue(Long userId, long generation) {
        return new TokenPair(issueAccessToken(userId, generation, UserRole.USER), issueRefreshToken());
    }

    /**
     * {@inheritDoc}
     *
     * <p>{@link #issue}와 유일하게 다른 점은 <b>{@code role} 클레임과 리프레시 부재</b>다. 수명·서명·세대는
     * 정식 토큰과 동일하게 간다 — 게스트라고 검증을 느슨하게 할 이유가 없다.
     */
    @Override
    public IssuedToken issueGuestAccessToken(Long guestUserId, long generation) {
        return issueAccessToken(guestUserId, generation, UserRole.GUEST);
    }

    private IssuedToken issueAccessToken(Long userId, long generation, UserRole role) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(accessTokenTtl);

        // 이메일·닉네임은 담지 않는다. JWT는 서명됐을 뿐 암호화되지 않아 누구나 내용을 디코드할 수 있다.
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(String.valueOf(userId))
                .claim(CLAIM_TOKEN_ID, UUID.randomUUID().toString())
                .claim(CLAIM_GENERATION, generation)
                .claim(CLAIM_ROLE, role.name())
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

    /**
     * {@inheritDoc}
     *
     * <p>서명·만료는 {@link JwtDecoder}가, <b>취소 여부는 블랙리스트</b>가 판정한다.
     * 세 검사 중 무엇이 실패하든 <b>같은 예외</b>를 던진다 — 사유를 구분해 알려주면 공격자에게
     * "이 토큰은 서명은 맞는데 로그아웃됐다" 같은 정보를 준다(FR-004/SC-003).
     */
    @Override
    public AuthenticatedUser verify(String token) {
        Jwt jwt;
        try {
            jwt = decoder.decode(token); // 서명 불일치·만료·형식 오류 모두 JwtException
        } catch (JwtException e) {
            log.info("액세스 토큰 검증 실패: {}", e.getMessage());
            throw new UnauthenticatedException("로그인이 필요합니다.");
        }

        String tokenId = jwt.getClaimAsString(CLAIM_TOKEN_ID);
        // jti 없는 토큰은 취소 대상으로 지목할 수 없다 → 블랙리스트를 우회하는 토큰이 된다.
        // (그런 토큰으로 로그아웃하면 blacklist:null 키가 생겨 다른 토큰까지 오판한다.)
        // 우리 발급 경로는 항상 jti를 넣으므로 여기 걸리는 토큰은 우리가 만든 게 아니다.
        if (tokenId == null || tokenId.isBlank()) {
            log.info("jti 없는 액세스 토큰 — 우리가 발급한 토큰이 아니다");
            throw new UnauthenticatedException("로그인이 필요합니다.");
        }

        // 서명이 유효해도 로그아웃된 토큰이면 죽은 것이다. 이 조회 1회가 "즉시 강제 로그아웃"의 대가다.
        if (blacklist.isRevoked(tokenId)) {
            log.info("취소된 액세스 토큰 사용 시도: jti={}", tokenId);
            throw new UnauthenticatedException("로그인이 필요합니다.");
        }

        Long userId;
        try {
            userId = Long.valueOf(jwt.getSubject());
        } catch (NumberFormatException e) {
            log.info("액세스 토큰의 subject가 사용자 PK가 아님: {}", jwt.getSubject());
            throw new UnauthenticatedException("로그인이 필요합니다.");
        }

        // 개별 취소(블랙리스트)와 달리, 이건 "이 사용자의 옛 세대 토큰 전부"를 한 번에 죽인다.
        // 비밀번호 변경이 다른 기기의 세션을 즉시 끊는 것이 이 검사 하나에 달려 있다.
        //
        // ⚠️ 처음엔 "이 시각 이전 발급 토큰 무효"(타임스탬프)로 짰다가 테스트에서 뒤집혔다.
        // iat는 초 단위라 비밀번호 변경과 같은 초에 발급된 토큰이 비교를 통과해 살아남는다.
        // 정수 비교인 세대에는 그 창이 없다.
        // JSON 정수가 Integer로 올지 Long으로 올지는 파서에 달렸다 — 구체 타입에 기대지 않는다.
        Long generation = jwt.getClaim(CLAIM_GENERATION) instanceof Number n ? n.longValue() : null;
        // 세대 클레임이 없는 토큰은 현재 세대와 비교할 수 없다 → 거부한다(무효화를 우회하는 구멍이 된다).
        if (generation == null || generation != generationStore.current(userId)) {
            log.info("옛 세대(또는 세대 없는) 액세스 토큰 사용 시도: userId={}, tokenGen={}", userId, generation);
            throw new UnauthenticatedException("로그인이 필요합니다.");
        }

        return new AuthenticatedUser(userId, tokenId, jwt.getExpiresAt(), resolveRole(jwt));
    }

    /**
     * {@code role} 클레임 → {@link UserRole}.
     *
     * <p><b>없으면 {@link UserRole#USER}</b>(이 기능 배포 전에 발급된 토큰 — 거부하면 멀쩡한 사용자가 튕긴다).
     * <p><b>있는데 모르는 값이면 거부</b>한다. 모르는 값을 USER로 관대하게 처리하면 그게 곧 권한 상승 경로다.
     */
    private UserRole resolveRole(Jwt jwt) {
        String role = jwt.getClaimAsString(CLAIM_ROLE);
        if (role == null) {
            return UserRole.USER;
        }
        try {
            return UserRole.valueOf(role);
        } catch (IllegalArgumentException e) {
            log.info("알 수 없는 role 클레임: {}", role);
            throw new UnauthenticatedException("로그인이 필요합니다.");
        }
    }
}
