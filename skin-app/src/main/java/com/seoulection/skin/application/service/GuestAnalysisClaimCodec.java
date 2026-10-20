package com.seoulection.skin.application.service;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.seoulection.skin.domain.enums.PhotoAnalysisProvider;
import com.seoulection.skin.domain.enums.SkinCategory;
import com.seoulection.skin.domain.vo.CategoryScore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 비회원 분석 결과를 로그인 뒤 저장(claim)하기 위한 짧은 수명의 서명 토큰(HS256, {@code jwt.secret}).
 *
 * <p>JWT 는 암호화가 아니라 서명만 하므로 <b>사진·모델 원문은 넣지 않고</b> 화면에 이미 보인 사진 지표(신뢰 지표만)와
 * 리포트 꼬리표(공급자·모델 버전)만 담는다. {@code jti} 가 분석 id 다 — 1회 사용 기록의 키이자 비회원 피드백의 {@code guestAnalysisId}.
 *
 * <p>액세스 토큰과 같은 키로 서명하지만 서로 바꿔 쓸 수 없다 — 이 토큰의 subject 는 {@code guest-skin-analysis} 라
 * 게이트웨이가 액세스 토큰으로 받지 않고(subject 를 사용자 id 숫자로 읽는다), 거꾸로 액세스 토큰은 여기 subject 검사에서 걸린다.
 */
@Component
public class GuestAnalysisClaimCodec {

    static final String SUBJECT = "guest-skin-analysis";
    private static final int MAX_CATEGORIES = 30;

    private final JwtEncoder encoder;
    private final JwtDecoder decoder;
    private final Duration ttl;

    public GuestAnalysisClaimCodec(@Value("${jwt.secret}") String secret,
                                   @Value("${skin.guest-claim.ttl:2h}") Duration ttl) {
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalStateException("비회원 분석 저장 토큰의 서명 키(jwt.secret)는 최소 32바이트여야 한다.");
        }
        SecretKey key = new SecretKeySpec(keyBytes, "HmacSHA256");
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        this.decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        this.ttl = ttl;
    }

    /** 서명 검증을 통과한 저장 티켓. {@code skinTypeCode} 는 분석기가 준 값(자체 모델은 null). */
    public record Claim(String analysisId, Instant expiresAt, String provider, String modelVersion,
                        String skinTypeCode, List<CategoryScore> categories, Instant analyzedAt) {
    }

    public String issue(String analysisId, String provider, String modelVersion, String skinTypeCode,
                        List<CategoryScore> categories, Instant analyzedAt) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .subject(SUBJECT)
                .id(analysisId)
                .issuedAt(now)
                .expiresAt(now.plus(ttl))
                .claim("provider", provider)
                .claim("categories", categories.stream()
                        .map(c -> Map.<String, Object>of("key", c.key(), "score", c.score()))
                        .toList())
                .claim("analyzedAt", analyzedAt.toString());
        if (modelVersion != null) {
            claims.claim("modelVersion", modelVersion);
        }
        if (skinTypeCode != null) {
            claims.claim("skinTypeCode", skinTypeCode);
        }
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims.build()))
                .getTokenValue();
    }

    /** 서명·만료·형식을 검증한다. 무엇이든 어긋나면 {@link IllegalArgumentException}(400). 1회 사용 판정은 호출부가 한다. */
    public Claim verify(String token) {
        try {
            Jwt jwt = decoder.decode(token);
            if (!SUBJECT.equals(jwt.getSubject())) {
                throw new IllegalArgumentException("비회원 분석 토큰이 아니다.");
            }
            if (jwt.getId() == null || jwt.getId().isBlank() || jwt.getExpiresAt() == null) {
                throw new IllegalArgumentException("비회원 분석 토큰에 id 나 만료 시각이 없다.");
            }
            String provider = jwt.getClaimAsString("provider");
            if (PhotoAnalysisProvider.fromCode(provider).isEmpty()) {
                throw new IllegalArgumentException("모르는 분석기다: " + provider);
            }
            List<Map<String, Object>> raw = jwt.getClaim("categories");
            if (raw == null || raw.isEmpty() || raw.size() > MAX_CATEGORIES) {
                throw new IllegalArgumentException("비회원 분석 지표가 비어 있거나 너무 많다.");
            }
            List<CategoryScore> categories = raw.stream().map(GuestAnalysisClaimCodec::category).toList();
            return new Claim(jwt.getId(), jwt.getExpiresAt(), provider, jwt.getClaimAsString("modelVersion"),
                    jwt.getClaimAsString("skinTypeCode"), categories, Instant.parse(jwt.getClaimAsString("analyzedAt")));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("The saved analysis has expired or is invalid. Please analyze again.", e);
        }
    }

    private static CategoryScore category(Map<String, Object> raw) {
        String key = String.valueOf(raw.get("key"));
        if (SkinCategory.fromKey(key).isEmpty() || !(raw.get("score") instanceof Number number)) {
            throw new IllegalArgumentException("비회원 분석 지표 형식이 올바르지 않다.");
        }
        double score = number.doubleValue();
        if (score < 0 || score > 1) {
            throw new IllegalArgumentException("비회원 분석 점수 범위가 올바르지 않다.");
        }
        return new CategoryScore(key, score);
    }
}
