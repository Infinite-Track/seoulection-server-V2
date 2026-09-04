package com.seoulection.gateway;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import javax.crypto.spec.SecretKeySpec;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * 서명 검증기(HS256 대칭).
 *
 * <p>⚠️ <b>이 빈을 {@code GatewaySecurityConfig} 안에 두지 말 것 — 순환 참조가 된다.</b>
 * 그 설정은 {@code GatewayTokenFilter} 를 주입받고, 그 필터는 여기 있는 {@code JwtDecoder} 를
 * 주입받는다. 같은 클래스에 두면 "설정 → 필터 → 같은 설정"으로 돌아
 * {@code BeanCurrentlyInCreationException} 으로 기동이 죽는다(2026-09-03 실측).
 *
 * <p>⚠️ 비대칭(RS256) 전환은 <b>폐기됐다</b>(2026-09-01, R3 결정 변경) — 하류가 신원을 헤더로
 * 받게 되어 서명 키를 가질 이유가 사라졌다. 키는 게이트웨이와 identity 만 안다.
 */
@Configuration
public class GatewayTokenConfig {

    /**
     * <p>🔴 <b>Nimbus 는 짧은 시크릿을 거부하지 않는다</b>(likely-mistakes #14b) — 32바이트 미만이어도
     * 디코더가 조용히 만들어진다. 길이 검사를 직접 해 <b>기동을 실패</b>시킨다.
     *
     * <p>⚠️ {@code NimbusJwtDecoder} 는 기본 <b>60초의 시계 오차</b>를 허용한다. "만료된 토큰이 거부된다"를
     * 1분 이내 과거로 시험하면 통과해 버린다 — 테스트는 5분쯤 과거로 서명할 것.
     */
    @Bean
    JwtDecoder jwtDecoder(@Value("${jwt.secret}") String secret) {
        byte[] key = secret.getBytes(UTF_8);
        if (key.length < 32) {
            throw new IllegalStateException(
                    "jwt.secret 이 너무 짧다(HS256 은 최소 32바이트). 실제 길이=" + key.length
                            + "바이트. 짧은 키로 뜨느니 안 뜨는 게 낫다.");
        }
        return NimbusJwtDecoder
                .withSecretKey(new SecretKeySpec(key, "HmacSHA256"))
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
    }
}
