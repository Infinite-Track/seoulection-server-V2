package com.seoulection.gateway;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 게이트웨이가 <b>스스로 만드는</b> 오류의 형식을 고정한다(FR-003, T021·T022·T027).
 *
 * <p>🔴 <b>상태코드만 단언하면 이 테스트는 아무것도 지키지 못한다.</b> 401·404 는 형식이 깨져도
 * 그대로 나온다. 본문이 {@code ApiResponse} 인가, 헤더가 사유를 흘리지 않는가가 핵심이다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class GatewayErrorFormatTest {

    @Autowired
    MockMvc mockMvc;

    @Value("${jwt.secret}")
    String secret;

    @Test
    @DisplayName("서명이 틀린 토큰 → 401 이고 본문이 ApiResponse 형식이다")
    void badSignatureReturnsApiResponse() throws Exception {
        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + signedWith(
                                "wrong-secret-but-long-enough-for-hs256!!", Instant.now().plusSeconds(600))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.error.message").value("Please log in."))
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
    }

    @Test
    @DisplayName("🔴 만료된 토큰은 거부된다 — 5분 과거로 서명한다(디코더가 60초 오차를 허용한다)")
    void expiredTokenIsRejected() throws Exception {
        // ⚠️ 만료를 1분 이내 과거로 잡으면 NimbusJwtDecoder 의 기본 시계 오차(60초)에 먹혀
        //    **통과해 버린다**(likely-mistakes #14b). 그래서 5분이다.
        Instant expired = Instant.now().minus(5, ChronoUnit.MINUTES);

        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + signedWith(secret, expired)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"))
                // 🔴 "Jwt expired at ..." 같은 사유가 헤더로 새면 안 된다.
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
    }

    @Test
    @DisplayName("유효한 토큰이면 만료 검사를 통과한다 — 거부 테스트만 있으면 '늘 거부'도 통과한다")
    void validTokenPassesVerification() throws Exception {
        // ⚠️ 이 테스트가 없으면 "모든 토큰을 거부하는" 구현도 위 두 테스트를 통과한다.
        //    라우팅 대상이 떠 있지 않으므로 401 이 아님만 본다.
        mockMvc.perform(get("/api/v1/users/me")
                        .header(HttpHeaders.AUTHORIZATION,
                                "Bearer " + signedWith(secret, Instant.now().plusSeconds(600))))
                .andExpect(status().is(org.hamcrest.Matchers.not(401)));
    }

    @Test
    @DisplayName("어디에도 라우팅되지 않는 경로 → 토큰이 없으면 401 이다(기준 응답 그대로)")
    void unknownPathWithoutTokenIs401() throws Exception {
        // 🔴 이것을 404 로 "개선"하면 계약 위반이다(contracts/gateway-routes.md 검증 마지막 항목).
        //    분리 이전 실측이 401 이었고(baseline/index.tsv err_not_found), 기준 응답이 계약이다.
        //    바꾸려면 별도 결정으로 올리고 기준 응답을 다시 수집한다.
        mockMvc.perform(get("/api/v1/this-path-does-not-exist"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));
    }

    /** {@code exp} 를 지정해 HS256 으로 서명한 토큰. */
    private String signedWith(String key, Instant expiresAt) throws Exception {
        var claims = new JWTClaimsSet.Builder()
                .subject("1")
                .issueTime(new Date())
                .expirationTime(Date.from(expiresAt))
                .build();
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(key.getBytes(UTF_8)));
        return jwt.serialize();
    }
}
